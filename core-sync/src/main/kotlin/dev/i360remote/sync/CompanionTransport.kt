package dev.i360remote.sync

import dev.i360remote.domain.CameraCapabilities
import dev.i360remote.domain.CameraCommand
import dev.i360remote.domain.CameraTarget
import dev.i360remote.domain.CameraTelemetry
import dev.i360remote.domain.CameraTransport
import dev.i360remote.domain.CommandResult
import dev.i360remote.domain.ConnectionState
import dev.i360remote.domain.GpsFix
import dev.i360remote.domain.LinkState
import dev.i360remote.domain.TransportKind
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Companion Mode (lado reloj): el teléfono es dueño de la conexión BLE y del GPS; el reloj solo
 * refleja su estado y le envía órdenes. El enlace se considera perdido si el teléfono deja de
 * publicar estado durante [staleMs].
 */
class CompanionTransport(
    private val scope: CoroutineScope,
    private val sync: WearSyncManager,
    private val nowUtc: () -> Long = System::currentTimeMillis,
    private val staleMs: Long = 6_000,
) : CameraTransport {
    override val kind = TransportKind.COMPANION
    // La política de toggles la aplica el controlador del teléfono, que conoce el transporte real.
    override val capabilities = CameraCapabilities(
        explicitStartStop = true, statusQueries = true, settings = true, powerOff = true,
        wake = true, gpsStreaming = false, gpsContinuous = false, gpsMinIntervalMs = Long.MAX_VALUE,
    )
    private val _link = MutableStateFlow(LinkState.IDLE)
    override val link: StateFlow<LinkState> = _link.asStateFlow()
    private val _telemetry = MutableStateFlow(CameraTelemetry())
    override val telemetry: StateFlow<CameraTelemetry> = _telemetry.asStateFlow()
    private var node: String? = null
    private var watch: Job? = null

    /** Estado del teléfono tal cual (para la UI del reloj: GPS del teléfono, nombre de cámara...). */
    val phoneState get() = sync.remoteState

    override suspend fun connect(target: CameraTarget) {
        _link.value = LinkState.DISCOVERING
        val phone = sync.phoneNode() ?: run { _link.value = LinkState.IDLE; error("Teléfono no alcanzable o sin la app instalada") }
        node = phone
        _link.value = LinkState.CONNECTING
        sync.send(phone, SyncPaths.HELLO, ByteArray(0))
        watch?.cancel()
        watch = scope.launch {
            while (isActive) {
                val s = sync.remoteState.value
                val fresh = s != null && nowUtc() - s.sentAtUtc < staleMs
                if (s != null && fresh) _telemetry.value = s.telemetry
                _link.value = when {
                    !fresh -> if (_link.value == LinkState.READY) LinkState.LOST else _link.value
                    s!!.connection == ConnectionState.READY || s.connection == ConnectionState.RECORDING -> LinkState.READY
                    else -> LinkState.HANDSHAKING
                }
                if (_link.value == LinkState.LOST) return@launch
                delay(500)
            }
        }
        if (withTimeoutOrNull(10_000) { _link.first { it == LinkState.READY || it == LinkState.HANDSHAKING } } == null) {
            disconnect()
            error("El teléfono no publica estado: abre la app en el teléfono")
        }
    }

    override suspend fun disconnect() {
        watch?.cancel()
        _link.value = LinkState.IDLE
    }

    override suspend fun execute(command: CameraCommand): CommandResult {
        val n = node ?: return CommandResult.Failed("Sin teléfono")
        return sync.sendCommand(n, command)
    }

    override suspend fun wake(target: CameraTarget): CommandResult {
        val phone = node ?: sync.phoneNode() ?: return CommandResult.Failed("Teléfono no alcanzable o sin la app instalada")
        return sync.sendWake(phone, target)
    }

    override suspend fun sendGps(fix: GpsFix?) = false
}
