package dev.i360remote.domain

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/** Persistencia del recorrido (implementada en core-storage con Room). */
interface SessionRecorder {
    suspend fun begin(cameraName: String?, transport: TransportKind?, startUtc: Long): Long
    suspend fun point(sessionId: Long, fix: GpsFix)
    suspend fun end(sessionId: Long, endUtc: Long, stats: ActivityStats)
}

data class ActivityStats(
    val sessionId: Long? = null,
    val startUtc: Long? = null,
    val durationMs: Long = 0,
    val distanceM: Double = 0.0,
    val speedMps: Double? = null,
    val maxSpeedMps: Double = 0.0,
    val altitudeM: Double? = null,
    val points: Int = 0,
    val lastFix: GpsFix? = null,
)

/**
 * Abre una sesión local cuando la cámara CONFIRMA que graba y la cierra cuando confirma que ha
 * parado. Una pérdida de enlace no cierra la sesión: la cámara sigue grabando sola.
 */
class RecordingSessionManager(
    private val scope: CoroutineScope,
    private val session: CameraSessionManager,
    private val gps: GpsTelemetryProvider,
    private val recorder: SessionRecorder,
    private val nowUtc: () -> Long = System::currentTimeMillis,
    private val maxAccuracyForDistanceM: Double = 25.0,
) {
    private val _activity = MutableStateFlow(ActivityStats())
    val activity: StateFlow<ActivityStats> = _activity.asStateFlow()
    private val lock = Mutex()

    fun start() {
        scope.launch {
            session.state.distinctUntilChangedBy { it.telemetry.recording }.collect { st ->
                when (st.telemetry.recording) {
                    true -> begin(st)
                    false -> end()
                    null -> Unit // desconocido: no se toca la sesión
                }
            }
        }
        scope.launch { gps.fixes.collect { onFix(it) } }
    }

    private suspend fun begin(st: CameraStatus) = lock.withLock {
        if (_activity.value.sessionId != null) return@withLock
        val start = nowUtc()
        val id = recorder.begin(st.target?.name, st.transport, start)
        _activity.value = ActivityStats(sessionId = id, startUtc = start)
        session.diagnostics.log(LogKind.EVENT, "activity", "Sesión local #$id iniciada")
    }

    suspend fun end() = lock.withLock {
        val a = _activity.value
        val id = a.sessionId ?: return@withLock
        val end = nowUtc()
        val final = a.copy(durationMs = end - (a.startUtc ?: end))
        recorder.end(id, end, final)
        _activity.value = final.copy(sessionId = null)
        session.diagnostics.log(LogKind.EVENT, "activity", "Sesión local #$id cerrada (${final.points} puntos)")
    }

    private suspend fun onFix(fix: GpsFix) = lock.withLock {
        val a = _activity.value
        val id = a.sessionId ?: return@withLock
        recorder.point(id, fix)
        val prev = a.lastFix
        val usable = (fix.horizontalAccuracyM ?: Double.MAX_VALUE) <= maxAccuracyForDistanceM &&
            (prev?.horizontalAccuracyM ?: 0.0) <= maxAccuracyForDistanceM
        val add = if (prev != null && usable) haversineM(prev.latitude, prev.longitude, fix.latitude, fix.longitude) else 0.0
        _activity.value = a.copy(
            durationMs = fix.utcMillis - (a.startUtc ?: fix.utcMillis),
            distanceM = a.distanceM + add,
            speedMps = fix.speedMps,
            maxSpeedMps = maxOf(a.maxSpeedMps, fix.speedMps ?: 0.0),
            altitudeM = fix.altitudeM ?: a.altitudeM,
            points = a.points + 1,
            lastFix = fix,
        )
    }

    companion object {
        fun haversineM(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
            val r = 6_371_008.8
            val dLat = Math.toRadians(lat2 - lat1)
            val dLon = Math.toRadians(lon2 - lon1)
            val h = sin(dLat / 2).let { it * it } +
                cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLon / 2).let { it * it }
            return 2 * r * asin(sqrt(h))
        }
    }
}
