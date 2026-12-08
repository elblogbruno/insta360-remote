package dev.i360remote.protocol

import dev.i360remote.domain.CameraCommand
import dev.i360remote.domain.CameraTelemetry
import dev.i360remote.domain.CommandResult
import dev.i360remote.domain.ConnectionDiagnostics
import dev.i360remote.domain.GpsFix
import dev.i360remote.domain.LogKind
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Lógica del mando emulado (CE80), independiente de BluetoothGattServer.
 * [notify] envía una notificación por CE82 y devuelve si se entregó.
 */
class RemoteProtocolSession(
    private val notify: suspend (ByteArray) -> Boolean,
    private val diagnostics: ConnectionDiagnostics,
    private val nowUtc: () -> Long = System::currentTimeMillis,
) {
    private val _telemetry = MutableStateFlow(CameraTelemetry())
    val telemetry: StateFlow<CameraTelemetry> = _telemetry.asStateFlow()
    private val lock = Mutex()
    private var buttonSeq = 0

    /** La cámara activó notificaciones en CE82: nueva conexión, la secuencia vuelve a 0. */
    fun onSubscribed() {
        buttonSeq = 0
        _telemetry.value = CameraTelemetry()
    }

    fun onCameraWrite(bytes: ByteArray) {
        val msg = RemoteProtocol.parseInbound(bytes)
        if (msg == null) {
            diagnostics.log(LogKind.RX, "CE81", "Escritura no reconocida", bytes)
            return
        }
        when (msg.type) {
            RemoteProtocol.IN_SERIAL -> {
                val serial = msg.payload.toString(Charsets.US_ASCII)
                diagnostics.log(LogKind.RX, "CE81", "Serie de la cámara: $serial", bytes)
                _telemetry.update { it.copy(serial = serial) }
            }
            RemoteProtocol.IN_DISPLAY -> {
                val text = RemoteProtocol.displayText(msg) ?: return
                val secs = RemoteProtocol.recordingSeconds(text)
                // Mientras graba, la cámara envía ".HH:MM:SS"; en reposo, modo o autonomía.
                _telemetry.update {
                    it.copy(remoteDisplay = text, recording = secs != null, cameraRecordingSeconds = secs)
                }
            }
            else -> diagnostics.log(LogKind.RX, "CE81", "Tipo 0x%02X".format(msg.type), bytes)
        }
    }

    private suspend fun press(button: Int, state: Int = RemoteProtocol.STATE_CLICK): Boolean = lock.withLock {
        val frame = RemoteProtocol.button(buttonSeq, button, state)
        buttonSeq = (buttonSeq + 2) and 0xFF
        notify(frame).also { diagnostics.log(LogKind.TX, "CE82", "Botón $button/$state", frame) }
    }

    /** Apagado = power mantenido: tramas repetidas ~cada 20 ms durante ~2 s, cada una con SN nuevo. */
    private suspend fun holdPower(): Boolean {
        var delivered = 0
        repeat(100) {
            if (press(RemoteProtocol.BTN_POWER, RemoteProtocol.STATE_HELD)) delivered++
            delay(20)
        }
        return delivered > 80
    }

    suspend fun sendGps(fix: GpsFix?): Boolean {
        val frame = GpsPacketEncoder.remoteGpsFrame(fix, nowUtc())
        return lock.withLock { notify(frame) }.also {
            if (diagnostics.logGpsPackets) diagnostics.log(LogKind.TX, "CE82", if (fix == null) "GPS (sin fix, V)" else "GPS RMC", frame)
        }
    }

    /** El disparador es un toggle: el controlador ya comprobó el estado antes de llamar aquí. */
    suspend fun execute(cmd: CameraCommand): CommandResult {
        val ok = when (cmd) {
            CameraCommand.StartRecording, CameraCommand.StopRecording, is CameraCommand.TakePhoto -> press(RemoteProtocol.BTN_SHUTTER)
            CameraCommand.CycleMode -> press(RemoteProtocol.BTN_MODE)
            CameraCommand.PowerOff -> holdPower()
            CameraCommand.RefreshStatus -> return CommandResult.Ok("El mando solo recibe lo que la cámara publica")
            else -> return CommandResult.Unsupported("El GPS Remote no puede cambiar este ajuste")
        }
        return if (ok) CommandResult.Ok() else CommandResult.Failed("La notificación no se entregó a la cámara")
    }
}
