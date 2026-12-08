package dev.i360remote.domain

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.time.Instant

enum class LogKind { TX, RX, GATT, EVENT, ERROR }

data class LogEntry(val utcMillis: Long, val kind: LogKind, val channel: String, val message: String, val hex: String? = null)

data class DiagnosticsMetrics(
    val mtu: Int? = null,
    val subscriptions: Map<String, Boolean> = emptyMap(),
    val gpsSent: Long = 0,
    val gpsFailed: Long = 0,
    val gpsRateHz: Double = 0.0,
    val lastLatencyMs: Map<String, Long> = emptyMap(),
    val errors: Long = 0,
)

/** Registro en memoria (buffer circular) de paquetes, eventos GATT y métricas. */
class ConnectionDiagnostics(private val capacity: Int = 600, private val now: () -> Long = System::currentTimeMillis) {
    private val _entries = MutableStateFlow<List<LogEntry>>(emptyList())
    val entries: StateFlow<List<LogEntry>> = _entries.asStateFlow()
    private val _metrics = MutableStateFlow(DiagnosticsMetrics())
    val metrics: StateFlow<DiagnosticsMetrics> = _metrics.asStateFlow()

    /** Si es false, los paquetes GPS periódicos no se vuelcan (evita inundar el log a 10 Hz). */
    @Volatile var logGpsPackets = false

    /** Salida adicional (en Android, logcat con la etiqueta "i360") para depurar por adb. */
    @Volatile var sink: ((LogEntry) -> Unit)? = null

    fun log(kind: LogKind, channel: String, message: String, bytes: ByteArray? = null) {
        val e = LogEntry(now(), kind, channel, message, bytes?.toHex())
        _entries.update { (it + e).takeLast(capacity) }
        sink?.invoke(e)
        if (kind == LogKind.ERROR) _metrics.update { it.copy(errors = it.errors + 1) }
    }

    fun metrics(transform: (DiagnosticsMetrics) -> DiagnosticsMetrics) = _metrics.update(transform)

    fun latency(command: String, ms: Long) = _metrics.update { it.copy(lastLatencyMs = it.lastLatencyMs + (command to ms)) }

    fun clear() { _entries.value = emptyList() }

    fun export(): String = buildString {
        val m = _metrics.value
        appendLine("# Insta360 Remote — diagnóstico ${Instant.ofEpochMilli(now())}")
        appendLine("mtu=${m.mtu} subs=${m.subscriptions} gpsSent=${m.gpsSent} gpsFailed=${m.gpsFailed} gpsHz=${"%.2f".format(m.gpsRateHz)} errors=${m.errors}")
        appendLine("latencias=${m.lastLatencyMs}")
        _entries.value.forEach { appendLine("${Instant.ofEpochMilli(it.utcMillis)} ${it.kind} [${it.channel}] ${it.message}${it.hex?.let { h -> " | $h" } ?: ""}") }
    }
}

fun ByteArray.toHex(): String = joinToString(" ") { "%02X".format(it) }

fun String.hexToBytes(): ByteArray {
    val clean = filter { it.isLetterOrDigit() }
    require(clean.length % 2 == 0) { "Longitud hex impar" }
    return ByteArray(clean.length / 2) { clean.substring(it * 2, it * 2 + 2).toInt(16).toByte() }
}
