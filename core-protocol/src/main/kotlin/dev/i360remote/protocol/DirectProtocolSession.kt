package dev.i360remote.protocol

import dev.i360remote.domain.CameraCommand
import dev.i360remote.domain.CameraMode
import dev.i360remote.domain.CameraTelemetry
import dev.i360remote.domain.CommandResult
import dev.i360remote.domain.ConnectionDiagnostics
import dev.i360remote.domain.GpsFix
import dev.i360remote.domain.LogKind
import dev.i360remote.protocol.Insta360ProtocolCodec.Packet
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import java.util.TimeZone
import java.util.concurrent.ConcurrentHashMap

/**
 * Sesión del protocolo de control directo (BE80) independiente de Android.
 * El transporte solo aporta [writeFrame] (que trocea por MTU y serializa) y llama a [onNotification].
 */
class DirectProtocolSession(
    private val scope: CoroutineScope,
    private val writeFrame: suspend (ByteArray) -> Unit,
    private val diagnostics: ConnectionDiagnostics,
    private val elapsed: () -> Long = { System.nanoTime() / 1_000_000 },
    private val nowUtc: () -> Long = System::currentTimeMillis,
    private val onDead: (reason: String) -> Unit = {},
    val config: Config = Config(),
) {
    data class Config(
        val responseTimeoutMs: Long = 6_000,
        val photoTimeoutMs: Long = 25_000,
        val keepAliveMs: Long = 2_000,
        val silenceTimeoutMs: Long = 12_000,
        val capturePollMs: Long = 2_000,
        val slowPollMs: Long = 30_000,
        val maxConsecutiveTimeouts: Int = 3,
        /** X4/X5 necesitan campos extra en TAKE_PICTURE; la familia One R/X3 no. */
        val modernPhotoFields: Boolean = false,
    )

    data class Response(val status: Int, val seq: Int, val body: ByteArray) {
        val ok: Boolean get() = status == MessageCode.OK
    }

    private val _telemetry = MutableStateFlow(CameraTelemetry())
    val telemetry: StateFlow<CameraTelemetry> = _telemetry.asStateFlow()

    private val assembler = FrameAssembler()
    private val pending = ConcurrentHashMap<Int, CompletableDeferred<Response>>()
    private val writeLock = Mutex()
    private var seq = 0
    @Volatile private var lastRx = 0L
    @Volatile private var lastTx = 0L
    @Volatile private var lastAssemblerRx = 0L
    @Volatile private var cameraSendsKeepAlive = false
    @Volatile private var consecutiveTimeouts = 0
    private var background: Job? = null
    private var poll: Job? = null

    // Familia X3/One R: la cámara no cambia de modo por BLE (SET_OPTIONS 40/41 solo guarda el valor y
    // las órdenes 54/55 no existen: probado en X3, respuesta 400). Igual que la app Garmin, el modo lo
    // elige la app y se aplica en la orden de captura. VideoSubMode / PhotoSubMode (null = vídeo).
    @Volatile private var legacyVideo = 0
    @Volatile private var legacyPhoto: Int? = null
    private val modern get() = config.modernPhotoFields

    private fun publishLegacyMode() = _telemetry.update {
        it.copy(mode = CameraMode(legacyPhoto ?: CameraMode.NONE, if (legacyPhoto == null) legacyVideo else CameraMode.NONE, it.mode?.lens))
    }
    private val commandsInFlight = java.util.concurrent.atomic.AtomicInteger(0)
    private var syncEcho: CompletableDeferred<Unit>? = null

    // ------------------------------------------------------------------ recepción

    fun onNotification(bytes: ByteArray) {
        val now = elapsed()
        // Un trozo a medias que lleva >2 s esperando es basura de una trama perdida.
        if (assembler.pendingBytes > 0 && now - lastAssemblerRx > 2_000) assembler.reset()
        lastAssemblerRx = now
        lastRx = now
        assembler.push(bytes).forEach { handle(it) }
    }

    private fun handle(payload: ByteArray) {
        when (val p = Insta360ProtocolCodec.parse(payload)) {
            Packet.KeepAlive -> cameraSendsKeepAlive = true
            Packet.Sync -> { syncEcho?.complete(Unit); diagnostics.log(LogKind.RX, "BE82", "SYNC") }
            is Packet.Other -> diagnostics.log(LogKind.RX, "BE82", "Paquete tipo 0x%02X".format(p.type), payload)
            is Packet.Message -> if (p.isNotification) onCameraNotification(p, payload) else onResponse(p, payload)
        }
    }

    private fun onResponse(p: Packet.Message, raw: ByteArray) {
        val waiter = pending.remove(p.seq)
        if (waiter != null || diagnostics.logGpsPackets) {
            diagnostics.log(LogKind.RX, "BE82", "Respuesta ${MessageCode.name(p.code)} seq=${p.seq}", raw)
        }
        waiter?.complete(Response(p.code, p.seq, p.body))
    }

    private fun onCameraNotification(p: Packet.Message, raw: ByteArray) {
        diagnostics.log(LogKind.RX, "BE82", "Notificación ${MessageCode.name(p.code)}", raw)
        when (p.code) {
            MessageCode.NOTIFY_CAPTURE_STATUS -> _telemetry.update { CameraResponseDecoder.captureStatus(p.body, it) }
            MessageCode.NOTIFY_CAPTURE_STOPPED -> scope.launch { pollCaptureStatus() }
            MessageCode.NOTIFY_BATTERY_UPDATE -> _telemetry.update { CameraResponseDecoder.batteryUpdate(p.body, it) }
            MessageCode.NOTIFY_STORAGE_UPDATE, MessageCode.NOTIFY_STORAGE_FULL -> {
                _telemetry.update { CameraResponseDecoder.storageUpdate(p.body, it) }
                scope.launch { request(CameraCommandEncoder.getOptions(OptionType.STORAGE_STATE))?.let(::applyOptions) }
            }
            MessageCode.NOTIFY_SUBMODE_CHANGE -> _telemetry.update { CameraResponseDecoder.submodeChange(p.body, it) }
            MessageCode.NOTIFY_AUTHORIZATION_RESULT -> {
                val v = CameraResponseDecoder.authorizationStatus(p.body)
                _telemetry.update { it.copy(authorized = v == 0) }
            }
            MessageCode.NOTIFY_SHUTDOWN -> onDead("La cámara se está apagando")
        }
    }

    // ------------------------------------------------------------------ envío

    private suspend fun send(frame: ByteArray, log: String?, channel: String = "BE81") {
        writeLock.withLock {
            writeFrame(frame)
            lastTx = elapsed()
        }
        if (log != null) diagnostics.log(LogKind.TX, channel, log, frame)
    }

    private fun nextSeq(): Int {
        seq = if (seq >= 0x7FFFFF) 1 else seq + 1
        return seq
    }

    /** Envía y espera la respuesta correlacionada por seq. null = sin respuesta (no se reenvía). */
    suspend fun request(req: CameraCommandEncoder.Request, timeoutMs: Long = config.responseTimeoutMs): Response? {
        val s = nextSeq()
        val waiter = CompletableDeferred<Response>()
        pending[s] = waiter
        return try {
            send(Insta360ProtocolCodec.message(req.code, s, req.body), "${MessageCode.name(req.code)} seq=$s")
            val r = withTimeoutOrNull(timeoutMs) { waiter.await() }
            if (r == null) {
                consecutiveTimeouts++
                diagnostics.log(LogKind.ERROR, "BE81", "Sin respuesta a ${MessageCode.name(req.code)} seq=$s")
            } else {
                consecutiveTimeouts = 0
            }
            r
        } finally {
            pending.remove(s)
        }
    }

    // ------------------------------------------------------------------ ciclo de vida

    /** Handshake: SYNC, keepalive, hora, autorización opcional y primera lectura de estado. */
    suspend fun handshake(authorizationId: String?, syncTime: Boolean) {
        lastRx = elapsed()
        syncEcho = CompletableDeferred()
        send(Insta360ProtocolCodec.frame(Insta360ProtocolCodec.SYNC_PAYLOAD), "SYNC")
        withTimeoutOrNull(2_000) { syncEcho?.await() }
            ?: diagnostics.log(LogKind.EVENT, "BE82", "Sin eco de SYNC (opcional en firmware reciente)")
        send(Insta360ProtocolCodec.frame(Insta360ProtocolCodec.KEEPALIVE_PAYLOAD), "KEEPALIVE")

        // Primera petición = prueba de vida del protocolo. Sin respuesta, el handshake falla.
        val status = request(CameraCommandEncoder.getCaptureStatus())
            ?: throw IllegalStateException("La cámara no responde al protocolo BE80")
        _telemetry.update { CameraResponseDecoder.captureStatus(status.body, it) }

        if (syncTime) {
            val tz = TimeZone.getDefault().getOffset(nowUtc()) / 1000
            request(CameraCommandEncoder.setLocalTime(nowUtc() / 1000, tz))
        }
        if (authorizationId != null) {
            request(CameraCommandEncoder.checkAuthorization(authorizationId))?.let { r ->
                val v = CameraResponseDecoder.authorizationStatus(r.body)
                diagnostics.log(LogKind.EVENT, "auth", "CHECK_AUTHORIZATION → estado $v (si la cámara pregunta, acepta en pantalla)")
                _telemetry.update { it.copy(authorized = v == 0) }
            }
        }
        refreshStatus()
    }

    suspend fun refreshStatus() {
        pollCaptureStatus()
        // Una opción por petición: las respuestas grandes rompen clientes con MTU 23 (x5-protocol §2.4).
        for (type in listOf(
            OptionType.BATTERY_STATUS, OptionType.STORAGE_STATE, OptionType.FIRMWARE,
            OptionType.SERIAL_NUMBER, OptionType.CAMERA_TYPE,
        )) request(CameraCommandEncoder.getOptions(type))?.let(::applyOptions)
        if (modern) request(CameraCommandEncoder.getOptions(OptionType.PHOTO_SUB_MODE, OptionType.VIDEO_SUB_MODE))?.let(::applyOptions)
        else publishLegacyMode()
        request(CameraCommandEncoder.getActiveSensor())?.takeIf { it.ok }?.let { r ->
            _telemetry.update { CameraResponseDecoder.activeSensor(r.body, it) }
        }
        readResolution()
        readSelfTimer()
    }

    private fun applyOptions(r: Response) {
        if (r.ok) _telemetry.update { CameraResponseDecoder.options(r.body, it) }
    }

    suspend fun pollCaptureStatus() {
        request(CameraCommandEncoder.getCaptureStatus())?.takeIf { it.ok }?.let { r ->
            _telemetry.update { CameraResponseDecoder.captureStatus(r.body, it) }
        }
    }

    private suspend fun readResolution(): Int? {
        val r = request(CameraCommandEncoder.getPhotographyOption(Photography.RECORD_RESOLUTION, Photography.FM_NORMAL_VIDEO))
            ?.takeIf { it.ok } ?: return null
        val v = CameraResponseDecoder.photographyOption(r.body, Photography.RECORD_RESOLUTION)
        if (v != null) _telemetry.update { it.copy(videoResolution = v) }
        return v
    }

    private suspend fun readSelfTimer(): Int? {
        val r = request(CameraCommandEncoder.getPhotographyOption(Photography.SELF_TIMER, Photography.FM_NORMAL_IMAGE))
            ?.takeIf { it.ok } ?: return null
        val v = CameraResponseDecoder.photographyOption(r.body, Photography.SELF_TIMER)
        if (v != null) _telemetry.update { it.copy(selfTimerSeconds = v) }
        return v
    }

    /** Keepalive, sondeo de estado y watchdog de silencio. */
    fun startBackground() {
        background?.cancel()
        background = scope.launch {
            var lastCapturePoll = elapsed()
            var lastSlowPoll = elapsed()
            while (isActive) {
                delay(500)
                val now = elapsed()
                if (now - lastTx >= config.keepAliveMs) {
                    runCatching { send(Insta360ProtocolCodec.frame(Insta360ProtocolCodec.KEEPALIVE_PAYLOAD), null) }
                }
                if (cameraSendsKeepAlive && now - lastRx > config.silenceTimeoutMs) {
                    onDead("Sin datos de la cámara durante ${config.silenceTimeoutMs / 1000} s"); return@launch
                }
                // Timeouts solo cuentan si además la cámara está callada: mientras procesa una foto
                // deja de responder peticiones pero sigue enviando datos (keepalives/notificaciones).
                if (consecutiveTimeouts >= config.maxConsecutiveTimeouts && now - lastRx > config.silenceTimeoutMs) {
                    onDead("$consecutiveTimeouts peticiones seguidas sin respuesta"); return@launch
                }
                // Un solo sondeo a la vez y ninguno con una orden en curso: no se acumulan peticiones.
                if (now - lastCapturePoll >= config.capturePollMs && commandsInFlight.get() == 0 && poll?.isActive != true) {
                    lastCapturePoll = now
                    poll = launch { pollCaptureStatus() }
                }
                if (now - lastSlowPoll >= config.slowPollMs) {
                    lastSlowPoll = now
                    launch {
                        request(CameraCommandEncoder.getOptions(OptionType.BATTERY_STATUS))?.let(::applyOptions)
                        request(CameraCommandEncoder.getOptions(OptionType.STORAGE_STATE))?.let(::applyOptions)
                    }
                }
            }
        }
    }

    fun close() {
        background?.cancel()
        background = null
        pending.values.forEach { it.cancel() }
        pending.clear()
        assembler.reset()
    }

    fun updateLink(rssi: Int? = null, mtu: Int? = null) = _telemetry.update {
        it.copy(rssi = rssi ?: it.rssi, mtu = mtu ?: it.mtu)
    }

    // ------------------------------------------------------------------ órdenes

    suspend fun uploadGps(fix: GpsFix): Boolean = runCatching {
        val req = CameraCommandEncoder.uploadGps(fix)
        // Sin esperar respuesta: el GPS no debe bloquear ni acumular peticiones pendientes.
        send(Insta360ProtocolCodec.message(req.code, nextSeq(), req.body), if (diagnostics.logGpsPackets) "UPLOAD_GPS" else null)
    }.isSuccess

    suspend fun execute(cmd: CameraCommand): CommandResult {
        commandsInFlight.incrementAndGet()
        try {
            return executeInner(cmd)
        } finally {
            commandsInFlight.decrementAndGet()
            consecutiveTimeouts = 0 // una orden lenta (foto) no debe contar como enlace muerto
        }
    }

    private suspend fun executeInner(cmd: CameraCommand): CommandResult =
        if (!modern) executeLegacy(cmd) ?: executeCommon(cmd) else executeCommon(cmd)

    /** Órdenes con semántica propia en la familia X3 (tramas de la app Garmin). null = como en X4/X5. */
    private suspend fun executeLegacy(cmd: CameraCommand): CommandResult? = when (cmd) {
        CameraCommand.StartRecording -> confirmAfter(result(request(when (legacyVideo) {
            2 -> CameraCommandEncoder.startTimelapse(Photography.TL_VIDEO)
            3 -> CameraCommandEncoder.startCapture(CameraCommandEncoder.CAPTURE_HDR)
            1 -> CameraCommandEncoder.startCapture(CameraCommandEncoder.CAPTURE_BULLETTIME)
            else -> CameraCommandEncoder.startCapture(CameraCommandEncoder.CAPTURE_NORMAL)
        })))
        CameraCommand.StopRecording -> confirmAfter(result(request(when {
            _telemetry.value.captureState == 2 || legacyVideo == 2 -> CameraCommandEncoder.stopTimelapse(Photography.TL_VIDEO)
            legacyVideo == 3 -> CameraCommandEncoder.stopCapture(CameraCommandEncoder.CAPTURE_HDR)
            legacyVideo == 1 -> CameraCommandEncoder.stopCapture(CameraCommandEncoder.CAPTURE_BULLETTIME)
            else -> CameraCommandEncoder.stopCapture(CameraCommandEncoder.CAPTURE_NORMAL)
        })))
        is CameraCommand.TakePhoto -> {
            val mode = when (legacyPhoto) {
                1 -> CameraCommandEncoder.PICTURE_AEB
                4 -> CameraCommandEncoder.PICTURE_AEB_NIGHT
                else -> CameraCommandEncoder.PICTURE_NORMAL
            }
            result(request(CameraCommandEncoder.takePicture(cmd.gps, false, mode), config.photoTimeoutMs))
        }
        is CameraCommand.SetVideoSubMode -> {
            // Resolución y función de cmdSetHDR / cmdSetBullet / cmdSetTL; vídeo normal conserva la resolución.
            val cfg = when (cmd.subMode) {
                0 -> null
                3 -> 21 to Photography.FM_NORMAL_VIDEO
                1 -> 13 to Photography.FM_HIGH_FRAME_RATE
                2 -> 10 to Photography.FM_MOBILE_TIMELAPSE
                else -> return CommandResult.Unsupported("Modo no disponible en la X3")
            }
            val r = cfg?.let { (res, fm) -> result(request(CameraCommandEncoder.configureLegacyVideoMode(res, fm))) } ?: CommandResult.Ok()
            if (r is CommandResult.Ok) {
                legacyVideo = cmd.subMode; legacyPhoto = null; publishLegacyMode()
                CommandResult.Ok("${CameraMode.VIDEO_NAMES[cmd.subMode]} listo: se aplica al grabar (la pantalla de la cámara no cambia)")
            } else r
        }
        is CameraCommand.SetPhotoSubMode -> {
            if (cmd.subMode !in setOf(0, 1, 4)) CommandResult.Unsupported("Modo de foto no disponible en la X3")
            else {
                legacyPhoto = cmd.subMode; publishLegacyMode()
                CommandResult.Ok("${CameraMode.PHOTO_NAMES[cmd.subMode]} listo: se aplica al disparar la foto")
            }
        }
        is CameraCommand.SetVideoResolution -> {
            legacyVideo = 0; legacyPhoto = null; publishLegacyMode()
            null
        }
        is CameraCommand.SetLens -> CommandResult.Unsupported("La X3 rechaza el cambio de lente por BLE (500 «msg execute err»)")
        else -> null
    }

    private suspend fun executeCommon(cmd: CameraCommand): CommandResult = when (cmd) {
        CameraCommand.StartRecording -> {
            val m = _telemetry.value.mode
            val req = when {
                m?.isVideo == true && m.videoSubMode == 2 -> CameraCommandEncoder.startTimelapse(Photography.TL_VIDEO)
                m?.isPhoto == true && m.photoSubMode == 2 -> CameraCommandEncoder.startTimelapse(Photography.TL_INTERVAL_PHOTO)
                m?.isPhoto == true && m.photoSubMode == 7 -> CameraCommandEncoder.startTimelapse(Photography.TL_STARLAPSE)
                else -> CameraCommandEncoder.startCapture()
            }
            confirmAfter(result(request(req)))
        }
        CameraCommand.StopRecording -> {
            val req = when (_telemetry.value.captureState) {
                2 -> CameraCommandEncoder.stopTimelapse(Photography.TL_VIDEO)
                3 -> CameraCommandEncoder.stopTimelapse(Photography.TL_INTERVAL_PHOTO)
                19 -> CameraCommandEncoder.stopTimelapse(Photography.TL_STARLAPSE)
                else -> CameraCommandEncoder.stopCapture()
            }
            confirmAfter(result(request(req)))
        }
        is CameraCommand.TakePhoto ->
            result(request(CameraCommandEncoder.takePicture(cmd.gps, config.modernPhotoFields), config.photoTimeoutMs))
        is CameraCommand.SetVideoSubMode -> afterMode(result(request(CameraCommandEncoder.setVideoSubMode(cmd.subMode))))
        is CameraCommand.SetPhotoSubMode -> afterMode(result(request(CameraCommandEncoder.setPhotoSubMode(cmd.subMode))))
        is CameraCommand.SetLens -> {
            val r = result(request(CameraCommandEncoder.setActiveSensor(cmd.lens)))
            if (r is CommandResult.Ok) {
                request(CameraCommandEncoder.getActiveSensor())?.takeIf { it.ok }?.let { resp ->
                    _telemetry.update { CameraResponseDecoder.activeSensor(resp.body, it) }
                }
                afterMode(r)
            } else r
        }
        is CameraCommand.SetVideoResolution -> {
            val r = result(request(CameraCommandEncoder.setVideoResolution(cmd.resolution)))
            if (r !is CommandResult.Ok) r
            else when (val back = readResolution()) {
                cmd.resolution -> CommandResult.Ok("Resolución aplicada")
                null -> CommandResult.Unconfirmed("La cámara aceptó pero no devolvió el valor")
                else -> CommandResult.Unconfirmed("La cámara mantiene el valor $back (no compatible en este modo)")
            }
        }
        is CameraCommand.SetSelfTimer -> {
            val r = result(request(CameraCommandEncoder.setSelfTimer(cmd.seconds)))
            if (r !is CommandResult.Ok) r else {
                val back = readSelfTimer()
                if (back == cmd.seconds) CommandResult.Ok("Temporizador ${cmd.seconds} s")
                else CommandResult.Unconfirmed("Lectura de vuelta: $back")
            }
        }
        CameraCommand.PowerOff -> result(request(CameraCommandEncoder.shutdown()))
        CameraCommand.RefreshStatus -> { refreshStatus(); CommandResult.Ok() }
        CameraCommand.CycleMode -> CommandResult.Unsupported("En control directo se elige el modo explícitamente")
    }

    private fun result(r: Response?): CommandResult = when {
        r == null -> CommandResult.Unconfirmed("Sin respuesta de la cámara")
        r.ok -> CommandResult.Ok()
        else -> {
            val e = CameraResponseDecoder.error(r.body)
            CommandResult.Rejected(r.status, e?.message)
        }
    }

    /** Tras START/STOP se pide el estado real enseguida (la confirmación la evalúa el controlador). */
    private suspend fun confirmAfter(r: CommandResult): CommandResult {
        if (r is CommandResult.Ok) {
            pollCaptureStatus()
            scope.launch { delay(1_200); pollCaptureStatus() }
        }
        return r
    }

    private suspend fun afterMode(r: CommandResult): CommandResult {
        if (r is CommandResult.Ok) {
            request(CameraCommandEncoder.getOptions(OptionType.PHOTO_SUB_MODE, OptionType.VIDEO_SUB_MODE))?.let(::applyOptions)
            readResolution()
        }
        return r
    }
}
