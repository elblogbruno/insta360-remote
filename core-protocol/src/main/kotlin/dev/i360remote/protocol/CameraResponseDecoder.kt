package dev.i360remote.protocol

import dev.i360remote.domain.CameraMode
import dev.i360remote.domain.CameraTelemetry
import dev.i360remote.domain.Lens

/**
 * Traduce cuerpos protobuf de respuestas/notificaciones a cambios de [CameraTelemetry].
 * Todo lo que no se reconoce se ignora: nunca se rellena un campo por suposición.
 */
object CameraResponseDecoder {

    /** CameraCaptureState que implican una captura en curso que hay que detener explícitamente. */
    val RECORDING_STATES = setOf(1, 2, 3, 7, 9, 12, 13, 17, 18, 19, 20, 21, 22, 23, 24)

    data class Status(val code: Int, val errorCode: Int?, val message: String?)

    fun error(body: ByteArray): Status? = runCatching {
        val m = ProtoReader.parse(body)
        Status(0, m.int(1), m.string(2))
    }.getOrNull()

    /** CaptureStatus{1 state, 2 capture_time}; la respuesta a GET la envuelve en el campo 1. */
    fun captureStatus(body: ByteArray, t: CameraTelemetry): CameraTelemetry {
        val m = runCatching { ProtoReader.parse(body) }.getOrNull() ?: return t
        val inner = if (m.bytes(1) != null) m.message(1) ?: return t else m
        val state = inner.int(1) ?: 0 // proto3: ausente = 0 = NOT_CAPTURE
        val rec = state in RECORDING_STATES
        val secs = inner.long(2)?.takeIf { rec && it > 0 }
        return t.copy(captureState = state, recording = rec, cameraRecordingSeconds = if (rec) secs else null)
    }

    /** GetOptionsResp{1 types, 2 Options}. Options usa como número de campo el OptionType. */
    fun options(body: ByteArray, t: CameraTelemetry): CameraTelemetry {
        val m = runCatching { ProtoReader.parse(body) }.getOrNull() ?: return t
        val requested = m.longs(1).map { it.toInt() }.toSet()
        val o = m.message(2) ?: return t
        var r = t
        o.message(OptionType.BATTERY_STATUS)?.let { r = battery(it, r) }
        o.message(OptionType.STORAGE_STATE)?.let { s ->
            r = r.copy(cardState = s.int(1) ?: 0, storageFreeBytes = s.long(2), storageTotalBytes = s.long(3))
        }
        o.string(OptionType.FIRMWARE)?.let { r = r.copy(firmware = it) }
        o.string(OptionType.SERIAL_NUMBER)?.let { r = r.copy(serial = it) }
        o.string(OptionType.CAMERA_TYPE)?.let { r = r.copy(cameraType = it) }
        if (OptionType.PHOTO_SUB_MODE in requested || OptionType.VIDEO_SUB_MODE in requested) {
            val cur = r.mode ?: CameraMode(null, null)
            r = r.copy(
                mode = cur.copy(
                    photoSubMode = if (OptionType.PHOTO_SUB_MODE in requested) o.int(OptionType.PHOTO_SUB_MODE) ?: 0 else cur.photoSubMode,
                    videoSubMode = if (OptionType.VIDEO_SUB_MODE in requested) o.int(OptionType.VIDEO_SUB_MODE) ?: 0 else cur.videoSubMode,
                ),
            )
        }
        return r
    }

    /** BatteryStatus{1 power_type (1 = USB), 2 level, 3 scale}. */
    fun battery(b: ProtoMessage, t: CameraTelemetry): CameraTelemetry {
        val level = b.int(2) ?: return t
        val scale = b.int(3)?.takeIf { it > 0 } ?: 100
        return t.copy(batteryPercent = (level * 100 / scale).coerceIn(0, 100), charging = (b.int(1) ?: 0) == 1)
    }

    /** Notificación 0x2003: {1: BatteryStatus}. */
    fun batteryUpdate(body: ByteArray, t: CameraTelemetry): CameraTelemetry =
        runCatching { ProtoReader.parse(body).message(1) }.getOrNull()?.let { battery(it, t) } ?: t

    /** Notificación 0x2006: {1 card_state, 2 location}. Sin tamaños. */
    fun storageUpdate(body: ByteArray, t: CameraTelemetry): CameraTelemetry =
        runCatching { ProtoReader.parse(body) }.getOrNull()?.let { t.copy(cardState = it.int(1) ?: 0) } ?: t

    /** Notificación 0x2053: {1 photo sub-mode, 2 video sub-mode, 3 lente}. */
    fun submodeChange(body: ByteArray, t: CameraTelemetry): CameraTelemetry {
        val m = runCatching { ProtoReader.parse(body) }.getOrNull() ?: return t
        val lens = m.int(3)?.let { Lens.fromWire(it) } ?: t.mode?.lens
        return t.copy(mode = CameraMode(m.int(1) ?: 0, m.int(2) ?: 0, lens))
    }

    /** GetActiveSensorResp{1 device, 2 offset}. */
    fun activeSensor(body: ByteArray, t: CameraTelemetry): CameraTelemetry {
        val m = runCatching { ProtoReader.parse(body) }.getOrNull() ?: return t
        val lens = m.int(1)?.let { Lens.fromWire(it) } ?: return t
        return t.copy(mode = (t.mode ?: CameraMode(null, null)).copy(lens = lens))
    }

    /** GetPhotographyOptionsResp{1 types, 2 PhotographyOptions{tipo: valor}}. */
    fun photographyOption(body: ByteArray, type: Int): Int? {
        val m = runCatching { ProtoReader.parse(body) }.getOrNull() ?: return null
        if (type !in m.longs(1).map { it.toInt() }) return null
        return m.message(2)?.int(type) ?: 0
    }

    /** CheckAuthorizationResp{1 status}. El significado exacto varía por modelo: se registra en crudo. */
    fun authorizationStatus(body: ByteArray): Int? = runCatching { ProtoReader.parse(body).int(1) ?: 0 }.getOrNull()
}
