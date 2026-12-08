package dev.i360remote.protocol

/**
 * Protocolo del GPS Smart Remote (servicio CE80, el mando es el periférico).
 * Fuentes: pchwalek/insta360_ble_esp32 (probado en X3), TheAngryRaven/insta360-ble-gps-spec (X4, sniffer).
 */
object RemoteProtocol {
    const val BTN_POWER = 0x00
    const val BTN_MODE = 0x01
    const val BTN_SHUTTER = 0x02
    const val STATE_CLICK = 0x00
    const val STATE_HELD = 0x03

    const val IN_SERIAL = 0x07
    const val IN_DISPLAY = 0x10

    /** FC EF FE 86 <SN> 03 01 <BTN> <STATE>. SN avanza de 2 en 2 y vuelve a 0 en cada conexión. */
    fun button(seq: Int, button: Int, state: Int = STATE_CLICK): ByteArray = byteArrayOf(
        0xFC.toByte(), 0xEF.toByte(), 0xFE.toByte(), 0x86.toByte(), seq.toByte(), 0x03, 0x01, button.toByte(), state.toByte(),
    )

    /** Valor de CE83 (ESP32/X3: uint16 0x0201 almacenado little-endian). */
    val REMOTE_INFO_VALUE = byteArrayOf(0x01, 0x02)
    val SECONDARY_FFD3 = byteArrayOf(0x01, 0x90.toByte(), 0x1e, 0x30)
    val SECONDARY_FFD4 = byteArrayOf(0x01, 0x20, 0x00, 0x18)

    /**
     * Datos de fabricante de la baliza de encendido (sin el company id 0x004C, que Android añade):
     * 02 15 | 09 'ORBIT' 09 FF 0F 00 | sufijo de serie (6 ASCII) | 00 00 00 00 E4 01
     */
    fun wakeManufacturerData(serialSuffix: String): ByteArray {
        require(serialSuffix.length == 6 && serialSuffix.all { it.code in 0x21..0x7E }) { "El sufijo de serie debe tener 6 caracteres ASCII" }
        return byteArrayOf(0x02, 0x15, 0x09) + "ORBIT".toByteArray(Charsets.US_ASCII) +
            byteArrayOf(0x09, 0xFF.toByte(), 0x0F, 0x00) + serialSuffix.toByteArray(Charsets.US_ASCII) +
            byteArrayOf(0x00, 0x00, 0x00, 0x00, 0xE4.toByte(), 0x01)
    }
    const val APPLE_COMPANY_ID = 0x004C

    /** Escritura de la cámara en CE81: FE EF FE <type> <b4> <len> <payload>. */
    data class Inbound(val type: Int, val flag: Int, val payload: ByteArray)

    fun parseInbound(b: ByteArray): Inbound? {
        if (b.size < 6 || (b[0].toInt() and 0xFF) != 0xFE || (b[1].toInt() and 0xFF) != 0xEF || (b[2].toInt() and 0xFF) != 0xFE) return null
        val len = b[5].toInt() and 0xFF
        val end = minOf(b.size, 6 + len)
        return Inbound(b[3].toInt() and 0xFF, b[4].toInt() and 0xFF, b.copyOfRange(6, end))
    }

    /** Texto de la pantalla del mando (tipo 0x10): 4 bytes de control + ASCII. */
    fun displayText(i: Inbound): String? =
        if (i.type == IN_DISPLAY && i.payload.size > 4) i.payload.copyOfRange(4, i.payload.size).toString(Charsets.US_ASCII).trim() else null

    private val TIMER = Regex("""^\.(\d{2}):(\d{2}):(\d{2})$""")

    /** ".HH:MM:SS" = la cámara está grabando y lleva ese tiempo; null si el texto no es un temporizador. */
    fun recordingSeconds(display: String): Long? = TIMER.matchEntire(display)?.destructured?.let { (h, m, s) ->
        h.toLong() * 3600 + m.toLong() * 60 + s.toLong()
    }
}
