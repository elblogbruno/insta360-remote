package dev.i360remote.domain

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Punto de entrada de la UI para mandar órdenes. Políticas:
 *  - un solo comando en vuelo (los toques repetidos se rechazan como Busy);
 *  - nunca se envía un toggle con el estado de grabación desconocido;
 *  - grabar/detener solo se da por bueno cuando la cámara lo confirma;
 *  - sin confirmación se informa "Unconfirmed" y NO se reenvía.
 */
class CameraController(
    private val session: CameraSessionManager,
    private val elapsed: () -> Long = { System.nanoTime() / 1_000_000 },
    private val confirmTimeoutMs: Long = 8_000,
) {
    private val inFlight = Mutex()

    suspend fun execute(cmd: CameraCommand): CommandResult {
        val t = session.transport.value ?: return CommandResult.Failed("Sin transporte")
        val st = session.state.value
        if (!st.canCommand) return CommandResult.Failed("Cámara no lista (${st.connection})")
        if (!inFlight.tryLock()) return CommandResult.Busy("Ya hay un comando en curso")
        try {
            guard(cmd, st, t)?.let { return record(cmd, it) }
            session.repository.update { it.copy(pendingCommand = label(cmd)) }
            val t0 = elapsed()
            val raw = t.execute(cmd)
            session.diagnostics.latency(label(cmd), elapsed() - t0)
            val result = when {
                raw !is CommandResult.Ok -> raw
                cmd is CameraCommand.StartRecording -> awaitRecording(t, true)
                cmd is CameraCommand.StopRecording -> awaitRecording(t, false)
                else -> raw
            }
            return record(cmd, result)
        } finally {
            session.repository.update { it.copy(pendingCommand = null) }
            inFlight.unlock()
        }
    }

    private fun guard(cmd: CameraCommand, @Suppress("UNUSED_PARAMETER") st: CameraStatus, t: CameraTransport): CommandResult? {
        // Se lee la telemetría del transporte (fuente de verdad), no el estado combinado, que se
        // actualiza de forma asíncrona y podría ir un paso por detrás.
        val rec = t.telemetry.value.recording
        return when (cmd) {
            CameraCommand.StartRecording -> when {
                rec == true -> CommandResult.Ok("La cámara ya estaba grabando")
                rec == null && !t.capabilities.explicitStartStop ->
                    CommandResult.Unconfirmed("Estado de grabación desconocido: no se envía un disparo tipo toggle a ciegas")
                else -> null
            }
            CameraCommand.StopRecording -> when {
                rec == false -> CommandResult.Ok("La cámara no estaba grabando")
                rec == null && !t.capabilities.explicitStartStop ->
                    CommandResult.Unconfirmed("Estado de grabación desconocido: no se envía un disparo tipo toggle a ciegas")
                else -> null
            }
            is CameraCommand.TakePhoto -> if (rec == true && !t.capabilities.explicitStartStop)
                CommandResult.Unsupported("Con el mando emulado, el disparador detendría la grabación") else null
            else -> null
        }
    }

    private suspend fun awaitRecording(t: CameraTransport, expected: Boolean): CommandResult =
        withTimeoutOrNull(confirmTimeoutMs) { t.telemetry.first { it.recording == expected } }
            ?.let { CommandResult.Ok(if (expected) "Grabación confirmada por la cámara" else "Parada confirmada por la cámara") }
            ?: CommandResult.Unconfirmed("La cámara no confirmó el cambio en ${confirmTimeoutMs / 1000} s; no se reenvía")

    private fun record(cmd: CameraCommand, r: CommandResult): CommandResult {
        val text = "${label(cmd)}: ${describe(r)}"
        session.diagnostics.log(if (r is CommandResult.Ok) LogKind.EVENT else LogKind.ERROR, "command", text)
        session.repository.update { it.copy(lastResult = text) }
        return r
    }

    companion object {
        fun label(cmd: CameraCommand): String = when (cmd) {
            CameraCommand.StartRecording -> "Grabar"
            CameraCommand.StopRecording -> "Detener"
            is CameraCommand.TakePhoto -> "Foto"
            is CameraCommand.SetVideoSubMode -> "Modo vídeo ${cmd.subMode}"
            is CameraCommand.SetPhotoSubMode -> "Modo foto ${cmd.subMode}"
            is CameraCommand.SetLens -> "Lente ${cmd.lens}"
            is CameraCommand.SetVideoResolution -> "Resolución ${cmd.resolution}"
            is CameraCommand.SetSelfTimer -> "Temporizador ${cmd.seconds}s"
            CameraCommand.CycleMode -> "Cambiar modo"
            CameraCommand.PowerOff -> "Apagar"
            CameraCommand.RefreshStatus -> "Actualizar estado"
        }

        fun describe(r: CommandResult): String = when (r) {
            is CommandResult.Ok -> r.detail ?: "OK"
            is CommandResult.Rejected -> "rechazado (${r.status}) ${r.message.orEmpty()}"
            is CommandResult.Unconfirmed -> "sin confirmar — ${r.reason}"
            is CommandResult.Unsupported -> "no soportado — ${r.reason}"
            is CommandResult.Busy -> r.reason
            is CommandResult.Failed -> "error — ${r.reason}"
        }
    }
}
