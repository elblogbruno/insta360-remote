package dev.i360remote.domain

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.min

/** Estado combinado que consume la UI (teléfono, reloj, tile, complicación, notificación). */
data class CameraStatus(
    val connection: ConnectionState = ConnectionState.DISCONNECTED,
    val transport: TransportKind? = null,
    val target: CameraTarget? = null,
    val telemetry: CameraTelemetry = CameraTelemetry(),
    /** Reloj monótono local en el que empezó la grabación confirmada (corregido con la cámara). */
    val recordingStartedElapsed: Long? = null,
    val pendingCommand: String? = null,
    val lastResult: String? = null,
    val lastError: String? = null,
    val reconnectAttempt: Int = 0,
) {
    val simulated: Boolean get() = transport == TransportKind.SIMULATED
    val isRecording: Boolean get() = connection == ConnectionState.RECORDING
    val canCommand: Boolean get() = connection == ConnectionState.READY || connection == ConnectionState.RECORDING
    fun recordingSeconds(nowElapsed: Long): Long? = recordingStartedElapsed?.let { (nowElapsed - it).coerceAtLeast(0) / 1000 }
}

/** Fuente única de verdad del estado de la cámara. */
class CameraStateRepository {
    private val _state = MutableStateFlow(CameraStatus())
    val state: StateFlow<CameraStatus> = _state.asStateFlow()
    fun update(transform: (CameraStatus) -> CameraStatus) = _state.update(transform)
}

/**
 * Ciclo de vida de la conexión: conexión, handshake, detección de pérdida de enlace y reconexión
 * con backoff. Nunca envía comandos a la cámara por su cuenta (en particular, ningún toggle).
 */
@OptIn(ExperimentalCoroutinesApi::class)
class CameraSessionManager(
    private val scope: CoroutineScope,
    val diagnostics: ConnectionDiagnostics,
    private val elapsed: () -> Long = { System.nanoTime() / 1_000_000 },
    private val backoffMs: (attempt: Int) -> Long = { a -> min(15_000L, 1_000L shl min(a - 1, 4)) },
) {
    val repository = CameraStateRepository()
    val state: StateFlow<CameraStatus> get() = repository.state

    private val machine = ConnectionStateMachine { from, to ->
        diagnostics.log(LogKind.EVENT, "fsm", "Transición ignorada $from → $to")
    }
    private val _transport = MutableStateFlow<CameraTransport?>(null)
    val transport: StateFlow<CameraTransport?> = _transport.asStateFlow()

    @Volatile var autoReconnect: Boolean = true
    @Volatile private var reconnecting = false
    private var sessionJob: Job? = null

    init {
        scope.launch {
            _transport.flatMapLatest { t ->
                if (t == null) flowOf(null) else combine(t.link, t.telemetry) { l, tel -> Triple(t, l, tel) }
            }.collect { triple -> if (triple != null) onTransportUpdate(triple.first, triple.second, triple.third) }
        }
    }

    /** Cambia de transporte. Solo con la sesión parada: evita conexiones simultáneas incompatibles. */
    suspend fun attach(t: CameraTransport) {
        if (_transport.value === t) return
        disconnect()
        _transport.value = t
        repository.update { CameraStatus(transport = t.kind) }
        diagnostics.log(LogKind.EVENT, "session", "Transporte activo: ${t.kind}")
    }

    fun connect(target: CameraTarget) {
        val t = _transport.value ?: run {
            repository.update { it.copy(lastError = "No hay transporte configurado") }
            return
        }
        sessionJob?.cancel()
        repository.update { it.copy(target = target, lastError = null, reconnectAttempt = 0) }
        sessionJob = scope.launch {
            var attempt = 0
            while (isActive) {
                var failed = false
                try {
                    t.connect(target)
                    attempt = 0
                    reconnecting = false
                    repository.update { it.copy(reconnectAttempt = 0, lastError = null) }
                    t.link.first { it == LinkState.LOST || it == LinkState.IDLE }
                    diagnostics.log(LogKind.EVENT, "session", "Enlace perdido con ${target.name}")
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    failed = true
                    diagnostics.log(LogKind.ERROR, "session", "Conexión fallida: ${e.message}")
                    repository.update { it.copy(lastError = e.message ?: e.javaClass.simpleName) }
                }
                if (!autoReconnect) {
                    reconnecting = false
                    machine.transition(if (failed) ConnectionState.ERROR else ConnectionState.DISCONNECTED)
                    publishState()
                    break
                }
                attempt++
                reconnecting = true
                machine.transition(ConnectionState.RECONNECTING)
                repository.update { it.copy(reconnectAttempt = attempt) }
                publishState()
                runCatching { t.disconnect() }
                delay(backoffMs(attempt))
            }
        }
    }

    /** Desconexión pedida por el usuario o por un traspaso de control: no envía STOP a la cámara. */
    suspend fun disconnect() {
        sessionJob?.cancel()
        sessionJob = null
        reconnecting = false
        _transport.value?.let { runCatching { it.disconnect() } }
        machine.transition(ConnectionState.DISCONNECTED)
        publishState()
    }

    private fun onTransportUpdate(t: CameraTransport, link: LinkState, tel: CameraTelemetry) {
        val desired = when (link) {
            LinkState.ADVERTISING -> ConnectionState.ADVERTISING
            LinkState.DISCOVERING -> ConnectionState.DISCOVERING
            LinkState.CONNECTING -> ConnectionState.CONNECTING
            LinkState.HANDSHAKING -> ConnectionState.HANDSHAKING
            LinkState.READY -> if (tel.recording == true) ConnectionState.RECORDING else ConnectionState.READY
            LinkState.LOST, LinkState.IDLE -> if (reconnecting) ConnectionState.RECONNECTING else ConnectionState.DISCONNECTED
        }
        machine.transition(desired)
        val now = elapsed()
        repository.update { s ->
            val started = when {
                tel.recording != true -> if (tel.recording == false) null else s.recordingStartedElapsed
                tel.cameraRecordingSeconds != null -> {
                    val fromCamera = now - tel.cameraRecordingSeconds * 1000
                    // El reloj de la cámara manda; solo se corrige si la deriva supera 2 s.
                    if (s.recordingStartedElapsed == null || abs(s.recordingStartedElapsed - fromCamera) > 2_000) fromCamera
                    else s.recordingStartedElapsed
                }
                else -> s.recordingStartedElapsed ?: now
            }
            s.copy(connection = machine.state.value, transport = t.kind, telemetry = tel, recordingStartedElapsed = started)
        }
    }

    private fun publishState() = repository.update { it.copy(connection = machine.state.value) }
}
