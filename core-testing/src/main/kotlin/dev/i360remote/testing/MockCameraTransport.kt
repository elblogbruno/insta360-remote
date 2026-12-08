package dev.i360remote.testing

import dev.i360remote.domain.CameraCapabilities
import dev.i360remote.domain.CameraCommand
import dev.i360remote.domain.CameraMode
import dev.i360remote.domain.CameraTarget
import dev.i360remote.domain.CameraTelemetry
import dev.i360remote.domain.CameraTransport
import dev.i360remote.domain.CommandResult
import dev.i360remote.domain.GpsFix
import dev.i360remote.domain.Lens
import dev.i360remote.domain.LinkState
import dev.i360remote.domain.TransportKind
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update

/**
 * Cámara simulada para desarrollar la UI y para tests. Su [kind] es SIMULATED y la UI lo muestra
 * con una franja "SIMULACIÓN" permanente; el runtime solo lo instancia si el usuario lo elige.
 */
class MockCameraTransport(
    override val capabilities: CameraCapabilities = DIRECT_LIKE,
    private val latencyMs: Long = 150,
    /** Nº de intentos de conexión que fallarán antes de conectar (para probar la reconexión). */
    var failConnects: Int = 0,
    /** Si es false, la cámara "acepta" grabar pero nunca confirma (prueba de no-reenvío). */
    var confirmRecording: Boolean = true,
) : CameraTransport {
    override val kind = TransportKind.SIMULATED
    override val link = MutableStateFlow(LinkState.IDLE)
    override val telemetry = MutableStateFlow(CameraTelemetry())

    val executed = mutableListOf<CameraCommand>()
    val gpsSent = mutableListOf<GpsFix?>()
    var connectAttempts = 0
        private set

    override suspend fun connect(target: CameraTarget) {
        connectAttempts++
        link.value = LinkState.CONNECTING
        delay(latencyMs)
        if (failConnects > 0) {
            failConnects--
            link.value = LinkState.IDLE
            throw IllegalStateException("Simulación: la cámara no responde")
        }
        link.value = LinkState.HANDSHAKING
        delay(latencyMs)
        telemetry.update {
            it.copy(
                recording = it.recording ?: false, captureState = it.captureState ?: 0, batteryPercent = 87, charging = false,
                cardState = 0, storageFreeBytes = 98_000_000_000, storageTotalBytes = 128_000_000_000,
                mode = it.mode ?: CameraMode(CameraMode.NONE, 0, Lens.DUAL_360), videoResolution = it.videoResolution ?: 10,
                firmware = "SIM", serial = target.serialSuffix ?: "SIM000", cameraType = "Insta360 X3 (simulada)", rssi = -55,
            )
        }
        link.value = LinkState.READY
    }

    override suspend fun disconnect() { link.value = LinkState.IDLE }

    /** Simula la caída del enlace (la cámara sigue grabando). */
    fun dropLink() { link.value = LinkState.LOST }

    override suspend fun execute(command: CameraCommand): CommandResult {
        executed += command
        delay(latencyMs)
        when (command) {
            CameraCommand.StartRecording -> if (confirmRecording) telemetry.update { it.copy(recording = true, captureState = 1) }
            CameraCommand.StopRecording -> if (confirmRecording) telemetry.update { it.copy(recording = false, captureState = 0) }
            is CameraCommand.SetVideoSubMode -> telemetry.update { it.copy(mode = CameraMode(CameraMode.NONE, command.subMode, it.mode?.lens)) }
            is CameraCommand.SetPhotoSubMode -> telemetry.update { it.copy(mode = CameraMode(command.subMode, CameraMode.NONE, it.mode?.lens)) }
            is CameraCommand.SetLens -> telemetry.update { it.copy(mode = (it.mode ?: CameraMode(null, null)).copy(lens = command.lens)) }
            is CameraCommand.SetVideoResolution -> telemetry.update { it.copy(videoResolution = command.resolution) }
            CameraCommand.PowerOff -> link.value = LinkState.LOST
            else -> Unit
        }
        return CommandResult.Ok("simulado")
    }

    override suspend fun sendGps(fix: GpsFix?): Boolean {
        gpsSent += fix
        return true
    }

    companion object {
        val DIRECT_LIKE = CameraCapabilities(
            explicitStartStop = true, statusQueries = true, settings = true, powerOff = true, wake = false,
            gpsStreaming = true, gpsContinuous = false, gpsMinIntervalMs = 100,
        )
        val REMOTE_LIKE = DIRECT_LIKE.copy(explicitStartStop = false, statusQueries = false, settings = false, gpsContinuous = true)
    }
}

/** Proveedor GPS manual para tests: emite solo lo que el test le da. */
class FakeGpsProvider : dev.i360remote.domain.GpsTelemetryProvider {
    override val status = MutableStateFlow(dev.i360remote.domain.GpsStatus())
    private val _fixes = kotlinx.coroutines.flow.MutableSharedFlow<GpsFix>(extraBufferCapacity = 64)
    override val fixes = _fixes
    var running = false
    override fun start(intervalMs: Long) { running = true }
    override fun stop() { running = false }
    suspend fun emit(fix: GpsFix) = _fixes.emit(fix)
}

fun fix(utc: Long, lat: Double = 40.0, lon: Double = -3.7, received: Long = 0, acc: Double = 4.0, speed: Double = 5.0) =
    GpsFix(utc, lat, lon, 650.0, speed, 90.0, acc, 9, received)
