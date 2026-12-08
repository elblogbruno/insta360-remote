package dev.i360remote.protocol

import dev.i360remote.domain.GpsFix
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs

/**
 * Codificación de posiciones GPS reales hacia la cámara. Dos formatos:
 *
 * 1) BE80 · UPLOAD_GPS (0x35) · UploadGps{bytes gps = 1} con una estructura binaria LE de 53 bytes
 *    (app Garmin oficial para One R/X3 + documentación de la comunidad):
 *
 *        int64  epoch (s)          | uint16 ms | char 'A'
 *        double latitud  (abs)     | char 'N'/'S'
 *        double longitud (abs)     | char 'E'/'W'
 *        double velocidad (m/s) | double rumbo (°) | double altitud (m)
 *
 * 2) CE82 · trama 0x83 del GPS Smart Remote: NMEA RMC envuelto (capturado en X4 a 10 Hz).
 */
object GpsPacketEncoder {
    const val UPLOAD_GPS_STRUCT_SIZE = 53
    private const val KNOTS_PER_MPS = 1.9438444924406

    fun uploadGpsStruct(fix: GpsFix): ByteArray {
        val b = ByteBuffer.allocate(UPLOAD_GPS_STRUCT_SIZE).order(ByteOrder.LITTLE_ENDIAN)
        b.putLong(Math.floorDiv(fix.utcMillis, 1000L))
        b.putShort(Math.floorMod(fix.utcMillis, 1000L).toShort())
        b.put('A'.code.toByte())
        b.putDouble(abs(fix.latitude)); b.put((if (fix.latitude >= 0) 'N' else 'S').code.toByte())
        b.putDouble(abs(fix.longitude)); b.put((if (fix.longitude >= 0) 'E' else 'W').code.toByte())
        b.putDouble(fix.speedMps ?: 0.0)
        b.putDouble(fix.bearingDeg ?: 0.0)
        b.putDouble(fix.altitudeM ?: 0.0)
        return b.array()
    }

    /**
     * ExtraMetadata para TAKE_PICTURE con GPS: campo 11 (gps) = lat, lon, alt como doubles LE, más los
     * submensajes vacíos que envía la app Garmin oficial (13{6:1}, 19, 21, 23, 26, 44). Copia literal.
     */
    fun photoExtraMetadata(fix: GpsFix): ByteArray {
        val gps = ByteBuffer.allocate(24).order(ByteOrder.LITTLE_ENDIAN)
            .putDouble(fix.latitude).putDouble(fix.longitude).putDouble(fix.altitudeM ?: 0.0).array()
        val filler = byteArrayOf(
            0x6a, 0x02, 0x30, 0x01, 0x9a.toByte(), 0x01, 0x00, 0xaa.toByte(), 0x01, 0x00, 0xba.toByte(), 0x01, 0x00,
            0xd2.toByte(), 0x01, 0x00, 0xe2.toByte(), 0x02, 0x00,
        )
        return ProtoWriter().bytes(11, gps).toByteArray() + filler
    }

    // ---- NMEA para el modo mando (CE82) ----

    private val TIME = DateTimeFormatter.ofPattern("HHmmss.SSS", Locale.US).withZone(ZoneOffset.UTC)
    private val DATE = DateTimeFormatter.ofPattern("ddMMyy", Locale.US).withZone(ZoneOffset.UTC)

    /** Grados decimales → ddmm.mmmm conservando el signo. */
    fun degMin(v: Double): Double {
        val a = abs(v)
        val d = a.toInt()
        val m = (a - d) * 60.0
        return Math.copySign(d * 100 + m, v)
    }

    /**
     * RMC con las peculiaridades del mando (replicadas tal cual, no "corregidas"):
     * longitud con signo y hemisferio siempre 'E', y un campo extra 'V' final.
     * Sin fix ([fix] == null) se emite estado 'V' con campos vacíos: nunca coordenadas inventadas.
     */
    fun rmcSentence(fix: GpsFix?, nowUtcMillis: Long): String {
        val t = Instant.ofEpochMilli(fix?.utcMillis ?: nowUtcMillis)
        val body = if (fix == null) {
            "GNRMC,${TIME.format(t)},V,,,,E,,,${DATE.format(t)},0.0,W,N,V"
        } else {
            val lat = String.format(Locale.US, "%.4f", abs(degMin(fix.latitude)))
            val ns = if (fix.latitude >= 0) "N" else "S"
            val lon = String.format(Locale.US, "%.4f", degMin(fix.longitude))
            val kn = String.format(Locale.US, "%.2f", (fix.speedMps ?: 0.0) * KNOTS_PER_MPS)
            val course = String.format(Locale.US, "%.2f", fix.bearingDeg ?: 0.0)
            "GNRMC,${TIME.format(t)},A,$lat,$ns,$lon,E,$kn,$course,${DATE.format(t)},0.0,W,A,V"
        }
        return "$" + body + "*" + "%02X".format(nmeaChecksum(body))
    }

    /** XOR de todos los caracteres entre '$' y '*'. */
    fun nmeaChecksum(body: String): Int = body.removePrefix("$").fold(0) { acc, c -> acc xor c.code }

    private val REMOTE_PREFIX = byteArrayOf(','.code.toByte()) + "26.7".toByteArray() + byteArrayOf(','.code.toByte(), 0x07, ','.code.toByte())

    fun remoteGpsFrame(fix: GpsFix?, nowUtcMillis: Long): ByteArray {
        val payload = REMOTE_PREFIX + rmcSentence(fix, nowUtcMillis).toByteArray(Charsets.US_ASCII)
        require(payload.size <= 255)
        return byteArrayOf(0xFC.toByte(), 0xEF.toByte(), 0xFE.toByte(), 0x83.toByte(), 0x00, payload.size.toByte()) + payload
    }
}
