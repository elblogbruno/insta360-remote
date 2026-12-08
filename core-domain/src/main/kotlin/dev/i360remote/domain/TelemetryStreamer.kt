package dev.i360remote.domain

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

data class StreamStats(
    val active: Boolean = false,
    val sent: Long = 0,
    val failed: Long = 0,
    val skippedStale: Long = 0,
    val heartbeats: Long = 0,
    val rateHz: Double = 0.0,
    val lastSentElapsed: Long? = null,
)

/**
 * Envía a la cámara las posiciones reales del [GpsTelemetryProvider].
 *  - Nunca reenvía la misma posición ni inventa muestras: cada envío corresponde a un fix nuevo.
 *  - Descarta posiciones obsoletas (> [staleAfterMs]).
 *  - Transportes "continuos" (mando CE80) reciben un latido sin posición (estado V de NMEA) cuando
 *    no hay fix reciente, para que la cámara no considere desaparecido el mando.
 */
class TelemetryStreamer(
    private val scope: CoroutineScope,
    private val session: CameraSessionManager,
    private val gps: GpsTelemetryProvider,
    private val elapsed: () -> Long = { System.nanoTime() / 1_000_000 },
    @Volatile var intervalMs: Long = 1_000,
    private val staleAfterMs: Long = 3_000,
    private val heartbeatMs: Long = 1_000,
) {
    private val _stats = MutableStateFlow(StreamStats())
    val stats: StateFlow<StreamStats> = _stats.asStateFlow()
    private val sendLock = Mutex()
    private var lastFixUtc = Long.MIN_VALUE
    private var jobs: List<Job> = emptyList()

    fun start() {
        if (jobs.isNotEmpty()) return
        jobs = listOf(
            scope.launch { gps.fixes.collect { offer(it) } },
            scope.launch {
                while (isActive) {
                    delay(heartbeatMs)
                    heartbeatIfNeeded()
                }
            },
        )
    }

    fun stop() {
        jobs.forEach { it.cancel() }
        jobs = emptyList()
        _stats.update { it.copy(active = false) }
    }

    /** Público para tests. */
    suspend fun offer(fix: GpsFix) {
        val t = session.transport.value ?: return
        val st = session.state.value
        if (!shouldStream(t, st)) {
            _stats.update { it.copy(active = false) }
            return
        }
        val now = elapsed()
        if (now - fix.receivedElapsedMillis > staleAfterMs) {
            _stats.update { it.copy(skippedStale = it.skippedStale + 1) }
            return
        }
        sendLock.withLock {
            if (fix.utcMillis <= lastFixUtc) return
            val minGap = maxOf(intervalMs, t.capabilities.gpsMinIntervalMs)
            val last = _stats.value.lastSentElapsed
            // Tolerancia del 10 %: los fixes llegan con jitter y no queremos saltarnos uno de cada dos.
            if (last != null && now - last < minGap * 9 / 10) return
            val ok = t.sendGps(fix)
            if (ok) lastFixUtc = fix.utcMillis
            record(ok, now, heartbeat = false)
        }
    }

    private suspend fun heartbeatIfNeeded() {
        val t = session.transport.value ?: return
        if (!t.capabilities.gpsContinuous || !shouldStream(t, session.state.value)) return
        val now = elapsed()
        val last = _stats.value.lastSentElapsed
        if (last != null && now - last < heartbeatMs) return
        sendLock.withLock { record(t.sendGps(null), now, heartbeat = true) }
    }

    private fun shouldStream(t: CameraTransport, st: CameraStatus): Boolean =
        t.capabilities.gpsStreaming && st.canCommand &&
            (t.capabilities.gpsContinuous || t.telemetry.value.recording == true)

    private fun record(ok: Boolean, now: Long, heartbeat: Boolean) {
        _stats.update { s ->
            val dt = s.lastSentElapsed?.let { now - it }?.takeIf { it > 0 }
            val inst = dt?.let { 1000.0 / it } ?: 0.0
            s.copy(
                active = true,
                sent = s.sent + if (ok && !heartbeat) 1 else 0,
                heartbeats = s.heartbeats + if (ok && heartbeat) 1 else 0,
                failed = s.failed + if (ok) 0 else 1,
                rateHz = if (heartbeat) s.rateHz else if (s.rateHz == 0.0) inst else s.rateHz * 0.8 + inst * 0.2,
                lastSentElapsed = if (ok) now else s.lastSentElapsed,
            )
        }
        session.diagnostics.metrics {
            it.copy(gpsSent = _stats.value.sent, gpsFailed = _stats.value.failed, gpsRateHz = _stats.value.rateHz)
        }
    }
}
