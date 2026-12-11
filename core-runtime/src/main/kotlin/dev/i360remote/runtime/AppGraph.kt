package dev.i360remote.runtime

import android.content.Context
import android.content.Intent
import android.os.SystemClock
import androidx.core.content.ContextCompat
import dev.i360remote.bluetooth.BleSupport
import dev.i360remote.bluetooth.CameraScanner
import dev.i360remote.bluetooth.DirectBleTransport
import dev.i360remote.bluetooth.GpsRemoteTransport
import dev.i360remote.bluetooth.WakeAdvertiser
import dev.i360remote.domain.CameraCommand
import dev.i360remote.domain.CameraController
import dev.i360remote.domain.CameraSessionManager
import dev.i360remote.domain.CameraTarget
import dev.i360remote.domain.CameraTransport
import dev.i360remote.domain.CommandResult
import dev.i360remote.domain.ConnectionDiagnostics
import dev.i360remote.domain.ConnectionMode
import dev.i360remote.domain.ConnectionState
import dev.i360remote.domain.GpsQuality
import dev.i360remote.domain.LogKind
import dev.i360remote.domain.RecordingSessionManager
import dev.i360remote.domain.TelemetryStreamer
import dev.i360remote.domain.TransportKind
import dev.i360remote.domain.hexToBytes
import dev.i360remote.location.AndroidGpsTelemetryProvider
import dev.i360remote.storage.RoomSessionRecorder
import dev.i360remote.storage.Settings
import dev.i360remote.storage.SettingsStore
import dev.i360remote.storage.TrackDatabase
import dev.i360remote.sync.CompanionTransport
import dev.i360remote.sync.SyncCodec
import dev.i360remote.sync.SyncPaths
import dev.i360remote.sync.WearSyncManager
import dev.i360remote.testing.MockCameraTransport
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Inyección manual de dependencias compartida por las dos apps. Un único grafo por proceso: la UI,
 * el servicio en primer plano, la Tile y la complicación leen el mismo estado.
 */
class AppGraph private constructor(val context: Context, val isWatch: Boolean) {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val diagnostics = ConnectionDiagnostics()
    val settingsStore = SettingsStore(context, if (isWatch) ConnectionMode.WATCH_DIRECT else ConnectionMode.PHONE_DIRECT)
    val settings: StateFlow<Settings> = settingsStore.settings.stateIn(scope, SharingStarted.Eagerly, runBlocking { settingsStore.current() })

    val database = TrackDatabase.create(context)
    val gps = AndroidGpsTelemetryProvider(context)
    val session = CameraSessionManager(scope, diagnostics, elapsed = SystemClock::elapsedRealtime)
    val controller = CameraController(session, elapsed = SystemClock::elapsedRealtime)
    val streamer = TelemetryStreamer(scope, session, gps, elapsed = SystemClock::elapsedRealtime)
    val activity = RecordingSessionManager(scope, session, gps, RoomSessionRecorder(database.dao()))
    val audioRecorder = SyncedAudioRecorder(context, scope, diagnostics)
    val sync = WearSyncManager(context, scope, diagnostics)
    val scanner = CameraScanner(context)
    private val wake = WakeAdvertiser(context, diagnostics)

    // Un transporte de cada tipo, creado al usarse por primera vez.
    private val direct by lazy {
        DirectBleTransport(
            context, scope, diagnostics, wake,
            authorizationId = { if (settings.value.requestAuthorization) runBlocking { settingsStore.authorizationId() } else null },
            syncTime = { settings.value.syncCameraTime },
        )
    }
    private val remote by lazy { GpsRemoteTransport(context, scope, diagnostics, wake) }
    private val companion by lazy { CompanionTransport(scope, sync) }
    private val simulated by lazy { MockCameraTransport() }

    fun bleSupport() = BleSupport.of(context)

    /** El transporte que corresponde a los ajustes. La simulación solo si el usuario la eligió. */
    private fun transportFor(s: Settings): CameraTransport = when {
        isWatch && s.connectionMode == ConnectionMode.COMPANION -> companion
        s.transport == TransportKind.SIMULATED -> simulated
        s.transport == TransportKind.GPS_REMOTE -> remote
        else -> direct
    }

    init {
        diagnostics.sink = { e -> android.util.Log.i("i360", "${e.kind} [${e.channel}] ${e.message}" + (e.hex?.let { " | $it" } ?: "")) }
        sync.start()
        activity.start()
        streamer.start()
        diagnostics.log(LogKind.EVENT, "app", if (isWatch) "Reloj iniciado" else "Teléfono iniciado")

        scope.launch {
            settings.collect { s ->
                session.autoReconnect = s.autoReconnect
                streamer.intervalMs = s.gpsIntervalMs
                diagnostics.logGpsPackets = s.logGpsPackets
            }
        }
        // GPS: preadquisición mientras hay sesión (para tener fix al empezar a grabar). En ahorro de
        // energía, solo durante la grabación. En Companion el GPS lo pone el teléfono.
        scope.launch {
            session.state.map { st ->
                val s = settings.value
                val active = st.connection != ConnectionState.DISCONNECTED && st.connection != ConnectionState.ERROR &&
                    st.transport != TransportKind.COMPANION
                when {
                    !active -> null
                    s.powerSave && !st.isRecording -> null
                    else -> s.gpsIntervalMs
                }
            }.distinctUntilChanged().collect { interval ->
                if (interval == null) gps.stop() else gps.start(interval)
            }
        }
        if (!isWatch) {
            startPhoneCompanionDuties()
            // Audio sincronizado: graba automáticamente el micrófono elegido mientras la cámara graba.
            scope.launch {
                activity.activity.map { it.sessionId }.distinctUntilChanged().collect { sid ->
                    val s = settings.value
                    if (sid != null && s.recordAudio) audioRecorder.start(sid, s.preferredMicId)
                    else audioRecorder.stop()
                }
            }
            scope.launch {
                settings.map { it.recordAudio }.distinctUntilChanged().collect { enabled ->
                    if (!enabled) audioRecorder.stop()
                }
            }
        }
    }

    /** Lado teléfono del Companion Mode: publica estado y ejecuta órdenes del reloj. */
    private fun startPhoneCompanionDuties() {
        sync.onOwnershipRequested = {
            diagnostics.log(LogKind.EVENT, "sync", "Cediendo la cámara al reloj (la grabación continúa)")
            session.disconnect()
        }
        scope.launch {
            sync.commands.collect { (node, pair) ->
                val (id, cmd) = pair
                launch { sync.send(node, SyncPaths.RESULT, SyncCodec.encodeResult(id, command(cmd))) }
            }
        }
        scope.launch {
            sync.wakeRequests.collect { (node, pair) ->
                val (id, requestedTarget) = pair
                launch {
                    val target = requestedTarget ?: session.state.value.target ?: settings.value.lastCamera
                    val res = if (target != null) {
                        wake(target)
                    } else {
                        CommandResult.Failed("No hay cámara guardada en el teléfono")
                    }
                    sync.send(node, SyncPaths.RESULT, SyncCodec.encodeResult(id, res))
                }
            }
        }
        scope.launch {
            while (isActive) {
                val st = session.state.value
                if (st.connection != ConnectionState.DISCONNECTED) {
                    val g = gps.status.value
                    sync.broadcast(
                        SyncPaths.STATE,
                        SyncCodec.encodeState(
                            st, st.recordingSeconds(SystemClock.elapsedRealtime()), g.quality, g.satellitesUsed, System.currentTimeMillis(),
                        ),
                    )
                }
                delay(if (st.isRecording) 1_000 else 2_000)
            }
        }
    }

    /** Conecta según los ajustes. Pide antes la cámara al otro dispositivo (traspaso sin parar la grabación). */
    private var connectJob: kotlinx.coroutines.Job? = null

    fun connect(target: CameraTarget) {
        // Toques repetidos en "Conectar": solo cuenta el último (antes se solapaban varias conexiones).
        connectJob?.cancel()
        connectJob = scope.launch {
            val s = settings.value
            val t = transportFor(s)
            if (t.kind != TransportKind.COMPANION && t.kind != TransportKind.SIMULATED) {
                if (!sync.requestOwnership()) diagnostics.log(LogKind.EVENT, "sync", "El otro dispositivo no respondió al traspaso")
            }
            session.attach(t)
            settingsStore.rememberCamera(target)
            ContextCompat.startForegroundService(context, Intent(context, CameraForegroundService::class.java))
            session.connect(target)
        }
    }

    fun disconnect() = scope.launch { session.disconnect() }

    /** Órdenes desde UI, Tile o reloj. Las fotos llevan la posición actual si es reciente. */
    suspend fun command(cmd: CameraCommand): CommandResult {
        val c = if (cmd is CameraCommand.TakePhoto && cmd.gps == null) {
            val st = gps.status.value
            val fresh = st.lastFix?.takeIf { st.quality != GpsQuality.STALE && st.quality != GpsQuality.SEARCHING }
            CameraCommand.TakePhoto(fresh)
        } else cmd
        return controller.execute(c)
    }

    private var wakeJob: kotlinx.coroutines.Job? = null

    /**
     * Despierta la cámara por Wake-on-BLE (baliza ORBIT) y se autoconecta en cuanto aparece en BLE.
     * En Companion Mode (reloj), reenvía la petición al teléfono y enlaza la sesión Companion.
     */
    suspend fun wake(target: CameraTarget?): CommandResult {
        val t = transportFor(settings.value)
        if (t.kind == TransportKind.COMPANION) {
            session.repository.update { it.copy(lastError = null, lastResult = "Pidiendo al teléfono encender…") }
            diagnostics.log(LogKind.EVENT, "wake", "Solicitando Wake-on-BLE al teléfono")
            val phone = sync.phoneNode()
                ?: return CommandResult.Failed("Teléfono no alcanzable o sin la app instalada").also { r ->
                    session.repository.update { it.copy(lastError = r.reason) }
                }
            val res = sync.sendWake(phone, target)
            when (res) {
                is CommandResult.Ok -> {
                    session.repository.update { it.copy(lastError = null, lastResult = res.detail ?: "Encendiendo desde el teléfono…") }
                    connect(target ?: CameraTarget("00:00:00:00:00:00", "Teléfono"))
                }
                is CommandResult.Failed -> session.repository.update { it.copy(lastError = res.reason) }
                is CommandResult.Unconfirmed -> session.repository.update { it.copy(lastResult = res.reason) }
                is CommandResult.Unsupported -> session.repository.update { it.copy(lastError = res.reason) }
                is CommandResult.Rejected -> session.repository.update { it.copy(lastError = res.message ?: "Rechazado (${res.status})") }
                is CommandResult.Busy -> session.repository.update { it.copy(lastResult = res.reason) }
            }
            return res
        }
        val cam = target ?: return CommandResult.Failed("No hay cámara guardada")
        if (t.kind == TransportKind.SIMULATED) {
            connect(cam)
            return CommandResult.Ok("Conectando cámara simulada")
        }
        val suffix = cam.serialSuffix ?: return CommandResult.Failed("No se conoce el sufijo de serie de la cámara")
        wakeJob?.cancel()
        session.repository.update { it.copy(target = cam, lastError = null, lastResult = "Encendiendo ${cam.name}…") }
        diagnostics.log(LogKind.EVENT, "wake", "Encendiendo ${cam.name} y esperando para autoconectar")

        val beaconJob = scope.launch { wake.wake(suffix, durationMs = 15_000) }
        wakeJob = beaconJob
        val found = try {
            delay(2_500)
            withTimeoutOrNull(18_000) {
                scanner.scan().first {
                    it.address.equals(cam.address, ignoreCase = true) ||
                        it.name.equals(cam.name, ignoreCase = true)
                }
            }
        } catch (_: Exception) {
            null
        } finally {
            beaconJob.cancel()
        }

        if (found != null) {
            diagnostics.log(LogKind.EVENT, "wake", "${cam.name} detectada (${found.rssi} dBm), conectando…")
            session.repository.update { it.copy(lastResult = "Cámara encendida, conectando…") }
            delay(1_500) // Margen para que el servidor GATT BE80 termine de arrancar.
        } else {
            diagnostics.log(LogKind.EVENT, "wake", "Fin de baliza; intentando conectar con ${cam.name}")
            session.repository.update { it.copy(lastResult = "Conectando con ${cam.name}…") }
        }
        connect(cam)
        return CommandResult.Ok(if (found != null) "Cámara encendida y conectando" else "Baliza enviada, conectando")
    }

    /** Consola de desarrollo (solo control directo): "código hex-del-cuerpo", p. ej. "15" o "7 0829120200". */
    suspend fun devConsole(line: String): String {
        val t = session.transport.value as? DirectBleTransport ?: return "La consola requiere Control directo conectado"
        val parts = line.trim().split(Regex("\\s+"), limit = 2)
        val code = parts[0].toIntOrNull() ?: return "Formato: <código decimal> [cuerpo hex]"
        val body = runCatching { parts.getOrNull(1)?.hexToBytes() ?: ByteArray(0) }.getOrElse { return "Hex inválido" }
        diagnostics.log(LogKind.EVENT, "console", "Petición manual código $code")
        return t.rawRequest(code, body)
    }

    companion object {
        @Volatile private var instance: AppGraph? = null
        fun get(context: Context, isWatch: Boolean = false): AppGraph =
            instance ?: synchronized(this) { instance ?: AppGraph(context.applicationContext, isWatch).also { instance = it } }

        /** Para componentes (Tile, servicio) que se crean después de la Application. */
        fun existing(): AppGraph = instance ?: error("AppGraph no inicializado: llama a AppGraph.get() en Application.onCreate")
    }
}
