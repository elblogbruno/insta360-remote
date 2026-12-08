package dev.i360remote.protocol

import java.io.ByteArrayOutputStream

/**
 * Codificación protobuf (wire format) mínima para los ~15 mensajes que usamos. Evita generar
 * código desde .proto: los esquemas se documentan en docs/PROTOCOL.md con sus números de campo.
 */
class ProtoWriter {
    private val out = ByteArrayOutputStream()

    private fun rawVarint(value: Long) {
        var v = value
        while (v and 0x7FL.inv() != 0L) {
            out.write(((v and 0x7F) or 0x80).toInt())
            v = v ushr 7
        }
        out.write(v.toInt())
    }

    private fun tag(field: Int, wire: Int) = rawVarint(((field shl 3) or wire).toLong())

    /** proto3: los valores por defecto (0) se omiten salvo que se pida lo contrario. */
    fun varint(field: Int, value: Long, omitDefault: Boolean = true) = apply {
        if (omitDefault && value == 0L) return@apply
        tag(field, 0); rawVarint(value)
    }

    fun varint(field: Int, value: Int, omitDefault: Boolean = true) = varint(field, value.toLong(), omitDefault)

    /** Repetido sin empaquetar (una etiqueta por valor), tal como lo envía la app oficial en GET/SET_OPTIONS. */
    fun repeatedVarint(field: Int, values: List<Int>) = apply { values.forEach { varint(field, it, omitDefault = false) } }

    /** Repetido empaquetado (como en SET_PHOTOGRAPHY_OPTIONS capturado de la app Garmin oficial). */
    fun packedVarint(field: Int, values: List<Int>) = apply {
        val inner = ProtoWriter().apply { values.forEach { rawVarint(it.toLong()) } }.toByteArray()
        bytes(field, inner, omitEmpty = false)
    }

    fun bytes(field: Int, value: ByteArray, omitEmpty: Boolean = true) = apply {
        if (omitEmpty && value.isEmpty()) return@apply
        tag(field, 2); rawVarint(value.size.toLong()); out.write(value)
    }

    fun string(field: Int, value: String) = bytes(field, value.toByteArray(Charsets.UTF_8))

    /** Submensaje; se escribe aunque esté vacío (p. ej. Options{} → "12 00"). */
    fun message(field: Int, build: ProtoWriter.() -> Unit) = bytes(field, ProtoWriter().apply(build).toByteArray(), omitEmpty = false)

    fun toByteArray(): ByteArray = out.toByteArray()
}

/** Mensaje decodificado: número de campo → valores (Long para varint/fixed, ByteArray para LEN). */
class ProtoMessage(val fields: Map<Int, List<Any>>) {
    fun long(field: Int): Long? = fields[field]?.lastOrNull() as? Long
    fun int(field: Int): Int? = long(field)?.toInt()
    fun bytes(field: Int): ByteArray? = fields[field]?.lastOrNull() as? ByteArray
    fun string(field: Int): String? = bytes(field)?.toString(Charsets.UTF_8)
    fun message(field: Int): ProtoMessage? = bytes(field)?.let { runCatching { ProtoReader.parse(it) }.getOrNull() }

    /** Acepta tanto la forma empaquetada como la no empaquetada de un campo repetido. */
    fun longs(field: Int): List<Long> = fields[field].orEmpty().flatMap { v ->
        when (v) {
            is Long -> listOf(v)
            is ByteArray -> ProtoReader.readPackedVarints(v)
            else -> emptyList()
        }
    }

    override fun toString(): String = fields.entries.joinToString(", ", "{", "}") { (k, v) ->
        "$k: " + v.joinToString("|") { x -> if (x is ByteArray) "[${x.size}B]" else x.toString() }
    }
}

object ProtoReader {
    fun parse(data: ByteArray): ProtoMessage {
        val fields = linkedMapOf<Int, MutableList<Any>>()
        var i = 0
        fun varint(): Long {
            var shift = 0
            var result = 0L
            while (true) {
                require(i < data.size) { "varint truncado" }
                val b = data[i++].toInt() and 0xFF
                result = result or ((b and 0x7F).toLong() shl shift)
                if (b and 0x80 == 0) return result
                shift += 7
                require(shift < 64) { "varint demasiado largo" }
            }
        }
        while (i < data.size) {
            val key = varint()
            val field = (key ushr 3).toInt()
            val value: Any = when ((key and 7).toInt()) {
                0 -> varint()
                1 -> { require(i + 8 <= data.size) { "fixed64 truncado" }; le(data, i, 8).also { i += 8 } }
                2 -> {
                    val len = varint().toInt()
                    require(len >= 0 && i + len <= data.size) { "LEN fuera de rango" }
                    data.copyOfRange(i, i + len).also { i += len }
                }
                5 -> { require(i + 4 <= data.size) { "fixed32 truncado" }; le(data, i, 4).also { i += 4 } }
                else -> throw IllegalArgumentException("wire type no soportado en campo $field")
            }
            fields.getOrPut(field) { mutableListOf() }.add(value)
        }
        return ProtoMessage(fields)
    }

    fun readPackedVarints(data: ByteArray): List<Long> = runCatching {
        val out = mutableListOf<Long>()
        var i = 0
        while (i < data.size) {
            var shift = 0
            var r = 0L
            while (true) {
                val b = data[i++].toInt() and 0xFF
                r = r or ((b and 0x7F).toLong() shl shift)
                if (b and 0x80 == 0) break
                shift += 7
            }
            out += r
        }
        out
    }.getOrDefault(emptyList())

    private fun le(d: ByteArray, off: Int, n: Int): Long {
        var r = 0L
        for (k in n - 1 downTo 0) r = (r shl 8) or (d[off + k].toLong() and 0xFF)
        return r
    }
}
