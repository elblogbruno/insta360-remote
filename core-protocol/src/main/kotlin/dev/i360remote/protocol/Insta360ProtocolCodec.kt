package dev.i360remote.protocol

import java.util.UUID

/** UUID GATT. Fuentes: pchwalek/insta360_ble_esp32 (X3), insta360ctl, x5-protocol.md. */
object BleUuids {
    private fun u16(v: String) = UUID.fromString("0000$v-0000-1000-8000-00805f9b34fb")

    // Arquitectura B: servicio de control de la cámara (la cámara es servidor GATT).
    val DIRECT_SERVICE: UUID = u16("be80")
    val DIRECT_WRITE: UUID = u16("be81")
    val DIRECT_NOTIFY: UUID = u16("be82")

    // Arquitectura A: servicio del GPS Smart Remote (el mando es servidor GATT).
    val REMOTE_SERVICE: UUID = u16("ce80")
    val REMOTE_CAMERA_WRITE: UUID = u16("ce81")
    val REMOTE_NOTIFY: UUID = u16("ce82")
    val REMOTE_INFO: UUID = u16("ce83")
    val REMOTE_SECONDARY_SERVICE: UUID = UUID.fromString("0000d0ff-3c17-d293-8e48-14fe2e4da212")
    fun remoteSecondary(short: String): UUID = UUID.fromString("0000$short-3c17-d293-8e48-14fe2e4da212")

    val CCCD: UUID = u16("2902")
}

/**
 * Framing del protocolo de control (BE81/BE82 y TCP 6666, idéntico en ambos):
 *
 *     [u32 LE longitud total incluyendo estos 4 bytes][payload]
 *
 * payload[0] = tipo: 0x04 MESSAGE, 0x05 KEEPALIVE ("05 00 00"), 0x06 SYNC ("06 00 00 syNceNdinS").
 * MESSAGE: 04 00 00 | code u16 LE | 02 (protobuf) | seq u24 LE | flags | 00 00 | cuerpo protobuf.
 * Verificado sobre hardware: ONE RS (samhaa/insta360-ble-api, Wi-Fi) y X5 (x5-protocol.md, BLE).
 */
object Insta360ProtocolCodec {
    const val TYPE_MESSAGE = 0x04
    const val TYPE_KEEPALIVE = 0x05
    const val TYPE_SYNC = 0x06
    const val CONTENT_PROTOBUF = 0x02
    const val FLAG_REQUEST = 0x80
    const val HEADER_SIZE = 16 // 4 de longitud + 12 de cabecera
    const val MAX_FRAME = 512 * 1024

    val SYNC_PAYLOAD: ByteArray = byteArrayOf(0x06, 0, 0) + "syNceNdinS".toByteArray(Charsets.US_ASCII)
    val KEEPALIVE_PAYLOAD: ByteArray = byteArrayOf(0x05, 0, 0)

    fun frame(payload: ByteArray): ByteArray = u32le(payload.size + 4) + payload

    fun message(code: Int, seq: Int, body: ByteArray = ByteArray(0), flags: Int = FLAG_REQUEST): ByteArray {
        val header = byteArrayOf(
            TYPE_MESSAGE.toByte(), 0, 0,
            (code and 0xFF).toByte(), (code shr 8 and 0xFF).toByte(),
            CONTENT_PROTOBUF.toByte(),
            (seq and 0xFF).toByte(), (seq shr 8 and 0xFF).toByte(), (seq shr 16 and 0xFF).toByte(),
            flags.toByte(), 0, 0,
        )
        return frame(header + body)
    }

    /** Trocea una trama para escribirla en varias escrituras GATT (MTU-3 bytes cada una). */
    fun chunk(frame: ByteArray, maxChunk: Int): List<ByteArray> {
        require(maxChunk > 0)
        return (frame.indices step maxChunk).map { frame.copyOfRange(it, minOf(it + maxChunk, frame.size)) }
    }

    sealed interface Packet {
        data object Sync : Packet
        data object KeepAlive : Packet
        data class Message(val code: Int, val seq: Int, val flags: Int, val body: ByteArray) : Packet {
            val isNotification: Boolean get() = code >= 0x2000
        }
        data class Other(val type: Int, val payload: ByteArray) : Packet
    }

    fun parse(payload: ByteArray): Packet {
        if (payload.isEmpty()) return Packet.Other(-1, payload)
        val type = payload[0].toInt() and 0xFF
        return when {
            type == TYPE_SYNC -> Packet.Sync
            type == TYPE_KEEPALIVE -> Packet.KeepAlive
            type == TYPE_MESSAGE && payload.size >= 12 -> Packet.Message(
                code = u16(payload, 3),
                seq = (payload[6].toInt() and 0xFF) or ((payload[7].toInt() and 0xFF) shl 8) or ((payload[8].toInt() and 0xFF) shl 16),
                flags = payload[9].toInt() and 0xFF,
                body = payload.copyOfRange(12, payload.size),
            )
            else -> Packet.Other(type, payload)
        }
    }

    fun u32le(v: Int) = byteArrayOf(v.toByte(), (v shr 8).toByte(), (v shr 16).toByte(), (v shr 24).toByte())
    fun u16(b: ByteArray, off: Int) = (b[off].toInt() and 0xFF) or ((b[off + 1].toInt() and 0xFF) shl 8)
}

/**
 * Reensambla tramas a partir de notificaciones (que pueden partir o juntar tramas).
 * Ante una longitud imposible descarta el buffer: un trozo perdido desincroniza el flujo y es
 * preferible perder una trama que interpretar basura.
 */
class FrameAssembler(private val maxFrame: Int = Insta360ProtocolCodec.MAX_FRAME) {
    private var buf = ByteArray(0)
    var desyncs = 0
        private set

    val pendingBytes: Int get() = buf.size

    fun push(chunk: ByteArray): List<ByteArray> {
        buf += chunk
        val out = mutableListOf<ByteArray>()
        while (buf.size >= 4) {
            val len = (buf[0].toLong() and 0xFF) or ((buf[1].toLong() and 0xFF) shl 8) or
                ((buf[2].toLong() and 0xFF) shl 16) or ((buf[3].toLong() and 0xFF) shl 24)
            if (len < 7 || len > maxFrame) {
                desyncs++
                buf = ByteArray(0)
                break
            }
            if (buf.size < len) break
            out += buf.copyOfRange(4, len.toInt())
            buf = buf.copyOfRange(len.toInt(), buf.size)
        }
        return out
    }

    fun reset() { buf = ByteArray(0) }
}
