package dev.i360remote.domain

/** Estados explícitos de la sesión (ver [ConnectionStateMachine]). */
enum class ConnectionState {
    DISCONNECTED, ADVERTISING, DISCOVERING, CONNECTING, HANDSHAKING, READY, RECORDING, RECONNECTING, ERROR
}

/** Cómo llega este dispositivo a la cámara. */
enum class TransportKind {
    /** Android = central GATT contra el servicio BE80 de la cámara. */
    DIRECT_BLE,
    /** Android = periférico que emula el GPS Smart Remote (servicio CE80). */
    GPS_REMOTE,
    /** Reloj que delega en el teléfono a través de la Data Layer. */
    COMPANION,
    /** Cámara simulada. Nunca se activa sola: el usuario la elige explícitamente. */
    SIMULATED,
}

enum class ConnectionMode { PHONE_DIRECT, WATCH_DIRECT, COMPANION }

/** SensorDevice del protocolo: 1 frontal, 2 trasera, 3 ambas (360°). */
enum class Lens(val wire: Int) {
    FRONT(1), REAR(2), DUAL_360(3);

    companion object {
        fun fromWire(v: Int): Lens? = entries.firstOrNull { it.wire == v }
    }
}

/**
 * Submodos tal como los reporta la cámara (enum PhotoSubMode / VideoSubMode).
 * 100 = "no aplica" (en modo foto el submodo de vídeo vale 100 y viceversa).
 */
data class CameraMode(val photoSubMode: Int?, val videoSubMode: Int?, val lens: Lens? = null) {
    val isVideo: Boolean get() = videoSubMode != null && videoSubMode != NONE
    val isPhoto: Boolean get() = photoSubMode != null && photoSubMode != NONE

    val label: String
        get() = when {
            isVideo -> VIDEO_NAMES[videoSubMode] ?: "Vídeo $videoSubMode"
            isPhoto -> PHOTO_NAMES[photoSubMode] ?: "Foto $photoSubMode"
            else -> "—"
        }

    companion object {
        const val NONE = 100
        val VIDEO_NAMES = mapOf(
            0 to "Vídeo", 1 to "Bullet Time", 2 to "Timelapse", 3 to "Vídeo HDR", 4 to "TimeShift",
            6 to "Loop", 11 to "PureVideo",
        )
        val PHOTO_NAMES = mapOf(
            0 to "Foto", 1 to "Foto HDR", 2 to "Intervalo", 3 to "Ráfaga", 4 to "Noche", 7 to "Starlapse",
        )
    }
}

/**
 * Valores del enum VideoResolution aplicables a la X3 en vídeo normal 360 (Garmin X3 / CIQ).
 * Solo para mostrar y elegir; la cámara confirma el valor real con una relectura.
 */
object X3Resolutions {
    val VIDEO = linkedMapOf(
        10 to "5.7K 30", 19 to "5.7K 25", 20 to "5.7K 24", 12 to "4K 50", 0 to "4K 30", 98 to "4K 25", 97 to "4K 24", 13 to "3K 100",
    )
    fun label(v: Int?) = v?.let { VIDEO[it] ?: "#$it" } ?: "—"
}

/** Instantánea de lo que la cámara ha comunicado. null = desconocido (nunca se rellena por suposición). */
data class CameraTelemetry(
    val recording: Boolean? = null,
    val captureState: Int? = null,
    /** Segundos de grabación según la propia cámara, si los informa. */
    val cameraRecordingSeconds: Long? = null,
    val batteryPercent: Int? = null,
    val charging: Boolean? = null,
    val cardState: Int? = null,
    val storageFreeBytes: Long? = null,
    val storageTotalBytes: Long? = null,
    val mode: CameraMode? = null,
    /** Valor del enum VideoResolution de la cámara. */
    val videoResolution: Int? = null,
    /** Temporizador de foto confirmado por la cámara (segundos; 0 = desactivado). */
    val selfTimerSeconds: Int? = null,
    val firmware: String? = null,
    val serial: String? = null,
    val cameraType: String? = null,
    val rssi: Int? = null,
    val mtu: Int? = null,
    /** Texto libre que muestra el mando físico (canal CE81 0x10). */
    val remoteDisplay: String? = null,
    val authorized: Boolean? = null,
)

/** Cámara objetivo: dirección BLE + nombre anunciado ("X3 ABC123"). */
data class CameraTarget(val address: String, val name: String) {
    /** Últimos 6 caracteres del nombre BLE = sufijo del número de serie (necesario para Wake-on-BLE). */
    val serialSuffix: String? get() = name.substringAfterLast(' ', "").takeIf { it.length == 6 }
    val model: String get() = name.substringBefore(' ')
}

data class GpsFix(
    val utcMillis: Long,
    val latitude: Double,
    val longitude: Double,
    val altitudeM: Double?,
    val speedMps: Double?,
    val bearingDeg: Double?,
    val horizontalAccuracyM: Double?,
    val satellites: Int?,
    /** Reloj monótono del dispositivo en el momento de recibir la posición. */
    val receivedElapsedMillis: Long,
)

enum class GpsQuality { NO_PERMISSION, DISABLED, SEARCHING, POOR, GOOD, EXCELLENT, STALE }

data class GpsStatus(
    val quality: GpsQuality = GpsQuality.DISABLED,
    val lastFix: GpsFix? = null,
    val satellitesUsed: Int? = null,
    val satellitesVisible: Int? = null,
) {
    companion object {
        fun qualityOf(fix: GpsFix?, nowElapsed: Long, staleAfterMs: Long): GpsQuality {
            if (fix == null) return GpsQuality.SEARCHING
            if (nowElapsed - fix.receivedElapsedMillis > staleAfterMs) return GpsQuality.STALE
            val acc = fix.horizontalAccuracyM ?: return GpsQuality.POOR
            return when {
                acc <= 5.0 -> GpsQuality.EXCELLENT
                acc <= 15.0 -> GpsQuality.GOOD
                else -> GpsQuality.POOR
            }
        }
    }
}

sealed interface CameraCommand {
    data object StartRecording : CameraCommand
    data object StopRecording : CameraCommand
    data class TakePhoto(val gps: GpsFix? = null) : CameraCommand
    data class SetVideoSubMode(val subMode: Int) : CameraCommand
    data class SetPhotoSubMode(val subMode: Int) : CameraCommand
    data class SetLens(val lens: Lens) : CameraCommand
    data class SetVideoResolution(val resolution: Int) : CameraCommand
    data class SetSelfTimer(val seconds: Int) : CameraCommand
    /** Pulsación del botón de modo del mando (solo GPS_REMOTE). */
    data object CycleMode : CameraCommand
    data object PowerOff : CameraCommand
    data object RefreshStatus : CameraCommand
}

sealed interface CommandResult {
    data class Ok(val detail: String? = null) : CommandResult
    /** La cámara respondió con un código de error (400/500/501...). */
    data class Rejected(val status: Int, val message: String?) : CommandResult
    /** Enviado, pero la cámara no confirmó el efecto: NO se reintenta automáticamente. */
    data class Unconfirmed(val reason: String) : CommandResult
    data class Unsupported(val reason: String) : CommandResult
    data class Busy(val reason: String) : CommandResult
    data class Failed(val reason: String) : CommandResult
}
