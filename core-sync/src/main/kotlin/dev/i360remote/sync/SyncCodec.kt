package dev.i360remote.sync

import dev.i360remote.domain.CameraCommand
import dev.i360remote.domain.CameraMode
import dev.i360remote.domain.CameraStatus
import dev.i360remote.domain.CameraTarget
import dev.i360remote.domain.CameraTelemetry
import dev.i360remote.domain.CommandResult
import dev.i360remote.domain.ConnectionState
import dev.i360remote.domain.GpsQuality
import dev.i360remote.domain.Lens
import dev.i360remote.domain.TransportKind

/** Rutas de la Wear OS Data Layer (MessageClient). */
object SyncPaths {
    const val STATE = "/i360/state"
    const val HELLO = "/i360/hello"
    const val COMMAND = "/i360/command"
    const val WAKE = "/i360/wake"
    const val RESULT = "/i360/result"
    const val OWNERSHIP_REQUEST = "/i360/ownership/request"
    const val OWNERSHIP_RELEASED = "/i360/ownership/released"
    const val CAPABILITY_PHONE = "i360_phone"
}

/** Estado reducido que el teléfono publica al reloj en Companion Mode. */
data class SyncState(
    val connection: ConnectionState,
    val transport: TransportKind?,
    val cameraName: String?,
    val telemetry: CameraTelemetry,
    val recordingSeconds: Long?,
    val gpsQuality: GpsQuality,
    val gpsSatellites: Int?,
    val lastResult: String?,
    val sentAtUtc: Long,
)

/**
 * Serialización texto "clave=valor" por línea: sin dependencias y fácil de inspeccionar en el
 * panel de diagnóstico. Los valores no pueden contener saltos de línea (se sustituyen).
 */
object SyncCodec {
    private fun enc(m: Map<String, Any?>) = m.entries.filter { it.value != null }
        .joinToString("\n") { "${it.key}=${it.value.toString().replace('\n', ' ')}" }.toByteArray(Charsets.UTF_8)

    private fun dec(b: ByteArray): Map<String, String> = b.toString(Charsets.UTF_8).lines()
        .mapNotNull { l -> l.indexOf('=').takeIf { it > 0 }?.let { l.substring(0, it) to l.substring(it + 1) } }.toMap()

    fun encodeState(s: CameraStatus, recordingSeconds: Long?, gps: GpsQuality, sats: Int?, now: Long): ByteArray {
        val t = s.telemetry
        return enc(
            mapOf(
                "conn" to s.connection, "transport" to s.transport, "camera" to s.target?.name, "rec" to t.recording,
                "recSec" to recordingSeconds, "bat" to t.batteryPercent, "chg" to t.charging, "card" to t.cardState,
                "free" to t.storageFreeBytes, "total" to t.storageTotalBytes, "photo" to t.mode?.photoSubMode,
                "video" to t.mode?.videoSubMode, "lens" to t.mode?.lens, "res" to t.videoResolution, "timer" to t.selfTimerSeconds, "rssi" to t.rssi,
                "display" to t.remoteDisplay, "gps" to gps, "sats" to sats, "result" to s.lastResult, "t" to now,
            ),
        )
    }

    fun decodeState(b: ByteArray): SyncState {
        val m = dec(b)
        val mode = if (m["photo"] != null || m["video"] != null || m["lens"] != null)
            CameraMode(m["photo"]?.toIntOrNull(), m["video"]?.toIntOrNull(), m["lens"]?.let { runCatching { Lens.valueOf(it) }.getOrNull() })
        else null
        return SyncState(
            connection = m["conn"]?.let { runCatching { ConnectionState.valueOf(it) }.getOrNull() } ?: ConnectionState.DISCONNECTED,
            transport = m["transport"]?.let { runCatching { TransportKind.valueOf(it) }.getOrNull() },
            cameraName = m["camera"],
            telemetry = CameraTelemetry(
                recording = m["rec"]?.toBooleanStrictOrNull(), batteryPercent = m["bat"]?.toIntOrNull(),
                charging = m["chg"]?.toBooleanStrictOrNull(), cardState = m["card"]?.toIntOrNull(),
                storageFreeBytes = m["free"]?.toLongOrNull(), storageTotalBytes = m["total"]?.toLongOrNull(),
                mode = mode, videoResolution = m["res"]?.toIntOrNull(), selfTimerSeconds = m["timer"]?.toIntOrNull(), rssi = m["rssi"]?.toIntOrNull(),
                remoteDisplay = m["display"], cameraRecordingSeconds = m["recSec"]?.toLongOrNull(),
            ),
            recordingSeconds = m["recSec"]?.toLongOrNull(),
            gpsQuality = m["gps"]?.let { runCatching { GpsQuality.valueOf(it) }.getOrNull() } ?: GpsQuality.DISABLED,
            gpsSatellites = m["sats"]?.toIntOrNull(),
            lastResult = m["result"],
            sentAtUtc = m["t"]?.toLongOrNull() ?: 0,
        )
    }

    fun encodeCommand(id: Long, c: CameraCommand): ByteArray {
        val (name, arg) = when (c) {
            CameraCommand.StartRecording -> "start" to null
            CameraCommand.StopRecording -> "stop" to null
            is CameraCommand.TakePhoto -> "photo" to null // el teléfono añade su propio GPS
            is CameraCommand.SetVideoSubMode -> "video" to c.subMode
            is CameraCommand.SetPhotoSubMode -> "photoMode" to c.subMode
            is CameraCommand.SetLens -> "lens" to c.lens.name
            is CameraCommand.SetVideoResolution -> "res" to c.resolution
            is CameraCommand.SetSelfTimer -> "timer" to c.seconds
            CameraCommand.CycleMode -> "cycle" to null
            CameraCommand.PowerOff -> "off" to null
            CameraCommand.RefreshStatus -> "refresh" to null
        }
        return enc(mapOf("id" to id, "cmd" to name, "arg" to arg))
    }

    fun decodeCommand(b: ByteArray): Pair<Long, CameraCommand>? {
        val m = dec(b)
        val id = m["id"]?.toLongOrNull() ?: return null
        val arg = m["arg"]
        val cmd = when (m["cmd"]) {
            "start" -> CameraCommand.StartRecording
            "stop" -> CameraCommand.StopRecording
            "photo" -> CameraCommand.TakePhoto()
            "video" -> CameraCommand.SetVideoSubMode(arg?.toIntOrNull() ?: return null)
            "photoMode" -> CameraCommand.SetPhotoSubMode(arg?.toIntOrNull() ?: return null)
            "lens" -> CameraCommand.SetLens(arg?.let { runCatching { Lens.valueOf(it) }.getOrNull() } ?: return null)
            "res" -> CameraCommand.SetVideoResolution(arg?.toIntOrNull() ?: return null)
            "timer" -> CameraCommand.SetSelfTimer(arg?.toIntOrNull() ?: return null)
            "cycle" -> CameraCommand.CycleMode
            "off" -> CameraCommand.PowerOff
            "refresh" -> CameraCommand.RefreshStatus
            else -> return null
        }
        return id to cmd
    }

    fun encodeWake(id: Long, target: CameraTarget?): ByteArray =
        enc(mapOf("id" to id, "addr" to target?.address, "name" to target?.name))

    fun decodeWake(b: ByteArray): Pair<Long, CameraTarget?>? {
        val m = dec(b)
        val id = m["id"]?.toLongOrNull() ?: return null
        val addr = m["addr"]
        val name = m["name"]
        val target = if (!addr.isNullOrBlank() && !name.isNullOrBlank()) CameraTarget(addr, name) else null
        return id to target
    }

    fun encodeResult(id: Long, r: CommandResult): ByteArray {
        val (kind, a, b) = when (r) {
            is CommandResult.Ok -> Triple("ok", r.detail, null)
            is CommandResult.Rejected -> Triple("rejected", r.message, r.status)
            is CommandResult.Unconfirmed -> Triple("unconfirmed", r.reason, null)
            is CommandResult.Unsupported -> Triple("unsupported", r.reason, null)
            is CommandResult.Busy -> Triple("busy", r.reason, null)
            is CommandResult.Failed -> Triple("failed", r.reason, null)
        }
        return enc(mapOf("id" to id, "kind" to kind, "msg" to a, "status" to b))
    }

    fun decodeResult(b: ByteArray): Pair<Long, CommandResult>? {
        val m = dec(b)
        val id = m["id"]?.toLongOrNull() ?: return null
        val msg = m["msg"]
        val r = when (m["kind"]) {
            "ok" -> CommandResult.Ok(msg)
            "rejected" -> CommandResult.Rejected(m["status"]?.toIntOrNull() ?: 0, msg)
            "unconfirmed" -> CommandResult.Unconfirmed(msg.orEmpty())
            "unsupported" -> CommandResult.Unsupported(msg.orEmpty())
            "busy" -> CommandResult.Busy(msg.orEmpty())
            else -> CommandResult.Failed(msg.orEmpty())
        }
        return id to r
    }
}
