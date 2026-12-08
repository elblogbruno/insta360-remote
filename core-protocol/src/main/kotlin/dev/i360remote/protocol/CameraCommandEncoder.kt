package dev.i360remote.protocol

import dev.i360remote.domain.GpsFix
import dev.i360remote.domain.Lens

/** Códigos del enum MessageCode de la app oficial (libOne.so / APK 2.37.5). */
object MessageCode {
    const val TAKE_PICTURE = 3
    const val START_CAPTURE = 4
    const val STOP_CAPTURE = 5
    const val SET_OPTIONS = 7
    const val GET_OPTIONS = 8
    const val SET_PHOTOGRAPHY_OPTIONS = 9
    const val GET_PHOTOGRAPHY_OPTIONS = 10
    const val GET_CURRENT_CAPTURE_STATUS = 15
    const val START_TIMELAPSE = 22
    const val STOP_TIMELAPSE = 23
    const val CHECK_AUTHORIZATION = 39
    const val OPEN_OLED = 49
    const val UPLOAD_GPS = 53
    const val SET_ACTIVE_SENSOR = 65
    const val GET_ACTIVE_SENSOR = 66
    const val SET_SHUTDOWN = 219

    // Códigos de estado en las respuestas.
    const val OK = 200
    const val BAD_REQUEST = 400
    const val ERROR = 500
    const val NOT_IMPLEMENTED = 501

    // Notificaciones (>= 0x2000).
    const val NOTIFY_BATTERY_UPDATE = 0x2003
    const val NOTIFY_BATTERY_LOW = 0x2004
    const val NOTIFY_SHUTDOWN = 0x2005
    const val NOTIFY_STORAGE_UPDATE = 0x2006
    const val NOTIFY_STORAGE_FULL = 0x2007
    const val NOTIFY_CAPTURE_STOPPED = 0x2009
    const val NOTIFY_CAPTURE_STATUS = 0x2010
    const val NOTIFY_AUTHORIZATION_RESULT = 0x2011
    const val NOTIFY_RECORD_WINDOW = 0x2040
    const val NOTIFY_SUBMODE_CHANGE = 0x2053

    fun name(code: Int): String = NAMES[code] ?: "0x%04X".format(code)

    private val NAMES = mapOf(
        TAKE_PICTURE to "TAKE_PICTURE", START_CAPTURE to "START_CAPTURE", STOP_CAPTURE to "STOP_CAPTURE",
        SET_OPTIONS to "SET_OPTIONS", GET_OPTIONS to "GET_OPTIONS", SET_PHOTOGRAPHY_OPTIONS to "SET_PHOTOGRAPHY_OPTIONS",
        GET_PHOTOGRAPHY_OPTIONS to "GET_PHOTOGRAPHY_OPTIONS", GET_CURRENT_CAPTURE_STATUS to "GET_CURRENT_CAPTURE_STATUS",
        START_TIMELAPSE to "START_TIMELAPSE", STOP_TIMELAPSE to "STOP_TIMELAPSE", CHECK_AUTHORIZATION to "CHECK_AUTHORIZATION",
        OPEN_OLED to "OPEN_OLED", UPLOAD_GPS to "UPLOAD_GPS", SET_ACTIVE_SENSOR to "SET_ACTIVE_SENSOR",
        GET_ACTIVE_SENSOR to "GET_ACTIVE_SENSOR", SET_SHUTDOWN to "SET_SHUTDOWN", OK to "200 OK",
        BAD_REQUEST to "400", ERROR to "500", NOT_IMPLEMENTED to "501",
        NOTIFY_BATTERY_UPDATE to "BATTERY_UPDATE", NOTIFY_BATTERY_LOW to "BATTERY_LOW", NOTIFY_SHUTDOWN to "SHUTDOWN",
        NOTIFY_STORAGE_UPDATE to "STORAGE_UPDATE", NOTIFY_STORAGE_FULL to "STORAGE_FULL",
        NOTIFY_CAPTURE_STOPPED to "CAPTURE_STOPPED", NOTIFY_CAPTURE_STATUS to "CURRENT_CAPTURE_STATUS",
        NOTIFY_AUTHORIZATION_RESULT to "AUTHORIZATION_RESULT", NOTIFY_RECORD_WINDOW to "TAKE_PHOTO_ON_REC_STATUS",
        NOTIFY_SUBMODE_CHANGE to "CAM_SUBMODE_CHANGE",
    )
}

/** OptionType (Options usa el mismo número de campo que el tipo). */
object OptionType {
    const val BATTERY_STATUS = 11
    const val LOCAL_TIME = 12
    const val TIME_ZONE = 13
    const val SERIAL_NUMBER = 15
    const val STORAGE_STATE = 20
    const val FIRMWARE = 30
    const val PHOTO_SUB_MODE = 40
    const val VIDEO_SUB_MODE = 41
    const val CAMERA_TYPE = 48
}

/** PhotographyOptionType / FunctionMode / TimelapseMode usados. */
object Photography {
    const val SELF_TIMER = 26
    const val RECORD_RESOLUTION = 31
    const val FM_NORMAL_IMAGE = 6
    const val FM_NORMAL_VIDEO = 7
    const val FM_MOBILE_TIMELAPSE = 2
    const val FM_HIGH_FRAME_RATE = 4
    const val TL_VIDEO = 1
    const val TL_INTERVAL_PHOTO = 2
    const val TL_STARLAPSE = 5
}

/**
 * Cuerpos protobuf de cada orden. Cada uno reproduce bytes observados en tráfico real; la fuente
 * concreta está en docs/PROTOCOL.md §B.
 */
object CameraCommandEncoder {
    data class Request(val code: Int, val body: ByteArray = ByteArray(0))

    /** StartCapture{mode = Capture_MODE_NORMAL} → "08 01". */
    /** StartCapture{mode: CaptureMode}: 1 normal, 2 bullet time, 3 HDR (tramas cmdStartRec de la app Garmin). */
    fun startCapture(captureMode: Int = CAPTURE_NORMAL) = Request(MessageCode.START_CAPTURE, ProtoWriter().varint(1, captureMode).toByteArray())

    /** StopCapture{2: mode}. La app Garmin envía "10 0N" con el mismo modo con que empezó. */
    fun stopCapture(captureMode: Int? = null) = Request(
        MessageCode.STOP_CAPTURE,
        if (captureMode == null) ByteArray(0) else ProtoWriter().varint(2, captureMode).toByteArray(),
    )

    const val CAPTURE_NORMAL = 1
    const val CAPTURE_BULLETTIME = 2
    const val CAPTURE_HDR = 3

    /** TakePicture.Mode */
    const val PICTURE_NORMAL = 0
    const val PICTURE_AEB = 1
    const val PICTURE_AEB_NIGHT = 4

    /** aeb_ev_bias literal de cmdSetPhotoHDR (app Garmin, columna X3/X2/ONE X). */
    private val GARMIN_HDR_EV_BIAS = byteArrayOf(0x27, 0x00, 0x4e)

    fun startTimelapse(mode: Int) = Request(MessageCode.START_TIMELAPSE, ProtoWriter().varint(1, mode).toByteArray())
    fun stopTimelapse(mode: Int) = Request(MessageCode.STOP_TIMELAPSE, ProtoWriter().varint(1, mode).toByteArray())

    /**
     * TakePicture. Familia "legacy" (One R/RS/X3): cuerpo vacío o con ExtraMetadata GPS idéntico al
     * que envía la app Garmin oficial. X4/X5 además necesitan raw_capture_type=3 y focusSensor=3.
     */
    fun takePicture(gps: GpsFix?, modernFields: Boolean, pictureMode: Int = PICTURE_NORMAL): Request {
        val w = ProtoWriter()
        if (pictureMode != PICTURE_NORMAL) w.varint(1, pictureMode)
        if (gps != null) w.bytes(2, GpsPacketEncoder.photoExtraMetadata(gps))
        if (pictureMode == PICTURE_AEB) w.bytes(3, GARMIN_HDR_EV_BIAS)
        if (modernFields) w.varint(4, 3).varint(6, 3)
        return Request(MessageCode.TAKE_PICTURE, w.toByteArray())
    }

    fun getOptions(vararg types: Int) = Request(MessageCode.GET_OPTIONS, ProtoWriter().repeatedVarint(1, types.toList()).toByteArray())

    /** SetOptions{option_types:[41], value: Options{41: n}} → "08 29 12 03 c8 02 n". */
    fun setVideoSubMode(n: Int) = Request(
        MessageCode.SET_OPTIONS,
        ProtoWriter().repeatedVarint(1, listOf(OptionType.VIDEO_SUB_MODE)).message(2) { varint(OptionType.VIDEO_SUB_MODE, n) }.toByteArray(),
    )

    fun setPhotoSubMode(n: Int) = Request(
        MessageCode.SET_OPTIONS,
        ProtoWriter().repeatedVarint(1, listOf(OptionType.PHOTO_SUB_MODE)).message(2) { varint(OptionType.PHOTO_SUB_MODE, n) }.toByteArray(),
    )

    fun setLocalTime(epochSeconds: Long, tzOffsetSeconds: Int) = Request(
        MessageCode.SET_OPTIONS,
        ProtoWriter().repeatedVarint(1, listOf(OptionType.LOCAL_TIME, OptionType.TIME_ZONE)).message(2) {
            varint(OptionType.LOCAL_TIME, epochSeconds)
            varint(OptionType.TIME_ZONE, tzOffsetSeconds.toLong())
        }.toByteArray(),
    )

    fun setActiveSensor(lens: Lens) = Request(MessageCode.SET_ACTIVE_SENSOR, ProtoWriter().varint(1, lens.wire).toByteArray())
    fun getActiveSensor() = Request(MessageCode.GET_ACTIVE_SENSOR)

    /** SetPhotographyOptions{[31] empaquetado, {31: res}, function_mode} → "0a 01 1f 12 03 f8 01 res 18 07". */
    /** Configuración de un modo de vídeo en la familia X3 (cmdSetHDR / cmdSetTL / cmdSetBullet de Garmin). */
    fun configureLegacyVideoMode(res: Int, functionMode: Int) = setPhotography(Photography.RECORD_RESOLUTION, res, functionMode)

    fun setVideoResolution(res: Int, functionMode: Int = Photography.FM_NORMAL_VIDEO) =
        setPhotography(Photography.RECORD_RESOLUTION, res, functionMode)

    fun setSelfTimer(seconds: Int) = setPhotography(Photography.SELF_TIMER, seconds, Photography.FM_NORMAL_IMAGE)

    private fun setPhotography(type: Int, value: Int, functionMode: Int) = Request(
        MessageCode.SET_PHOTOGRAPHY_OPTIONS,
        ProtoWriter().packedVarint(1, listOf(type)).message(2) { varint(type, value, omitDefault = true) }
            .varint(3, functionMode).toByteArray(),
    )

    fun getPhotographyOption(type: Int, functionMode: Int) = Request(
        MessageCode.GET_PHOTOGRAPHY_OPTIONS,
        ProtoWriter().repeatedVarint(1, listOf(type)).varint(2, functionMode).toByteArray(),
    )

    fun getCaptureStatus() = Request(MessageCode.GET_CURRENT_CAPTURE_STATUS)

    /** CheckAuthorization{1: id, 2: initiator_type = 2 (Android)}. */
    fun checkAuthorization(id: String) = Request(MessageCode.CHECK_AUTHORIZATION, ProtoWriter().string(1, id).varint(2, 2).toByteArray())

    fun uploadGps(fix: GpsFix) = Request(MessageCode.UPLOAD_GPS, ProtoWriter().bytes(1, GpsPacketEncoder.uploadGpsStruct(fix)).toByteArray())

    fun shutdown() = Request(MessageCode.SET_SHUTDOWN)
    fun openOled() = Request(MessageCode.OPEN_OLED)
}
