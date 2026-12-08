package dev.i360remote.location

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.GnssStatus
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.core.content.ContextCompat
import dev.i360remote.domain.GpsFix
import dev.i360remote.domain.GpsQuality
import dev.i360remote.domain.GpsStatus
import dev.i360remote.domain.GpsTelemetryProvider
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * GPS del propio dispositivo (teléfono o reloj) mediante LocationManager.GPS_PROVIDER: posiciones
 * GNSS reales, sin red ni Play Services, y con número de satélites. Las ubicaciones simuladas
 * (mock) se descartan. El reloj de referencia es SystemClock.elapsedRealtime().
 */
class AndroidGpsTelemetryProvider(private val context: Context) : GpsTelemetryProvider {
    private val lm = context.getSystemService(LocationManager::class.java)
    private val main = Handler(Looper.getMainLooper())
    private val _status = MutableStateFlow(GpsStatus())
    override val status: StateFlow<GpsStatus> = _status.asStateFlow()
    private val _fixes = MutableSharedFlow<GpsFix>(extraBufferCapacity = 64, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    override val fixes: SharedFlow<GpsFix> = _fixes.asSharedFlow()

    @Volatile private var intervalMs = 1_000L
    @Volatile private var running = false
    @Volatile private var satsUsed: Int? = null
    var rejectedMock = 0
        private set

    private val listener = LocationListener { onLocation(it) }

    private val gnss = object : GnssStatus.Callback() {
        override fun onSatelliteStatusChanged(s: GnssStatus) {
            val used = (0 until s.satelliteCount).count { s.usedInFix(it) }
            satsUsed = used
            _status.update { it.copy(satellitesUsed = used, satellitesVisible = s.satelliteCount) }
        }
        override fun onStopped() { _status.update { it.copy(satellitesUsed = null) } }
    }

    private val staleTicker = object : Runnable {
        override fun run() {
            if (!running) return
            val st = _status.value
            _status.value = st.copy(quality = GpsStatus.qualityOf(st.lastFix, SystemClock.elapsedRealtime(), staleAfterMs()))
            main.postDelayed(this, 1_000)
        }
    }

    private fun staleAfterMs() = maxOf(3_000L, intervalMs * 3)

    fun hasPermission() = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

    @SuppressLint("MissingPermission")
    override fun start(intervalMs: Long) {
        if (running && intervalMs == this.intervalMs) return
        stop()
        this.intervalMs = intervalMs
        if (!hasPermission()) { _status.value = GpsStatus(GpsQuality.NO_PERMISSION); return }
        if (lm == null || !lm.isProviderEnabled(LocationManager.GPS_PROVIDER)) { _status.value = GpsStatus(GpsQuality.DISABLED); return }
        running = true
        _status.update { it.copy(quality = GpsQuality.SEARCHING) }
        lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, intervalMs, 0f, listener, Looper.getMainLooper())
        lm.registerGnssStatusCallback(gnss, main)
        main.post(staleTicker)
    }

    override fun stop() {
        if (!running) return
        running = false
        lm?.removeUpdates(listener)
        lm?.unregisterGnssStatusCallback(gnss)
        main.removeCallbacks(staleTicker)
        _status.update { it.copy(quality = GpsQuality.DISABLED) }
    }

    private fun onLocation(loc: Location) {
        val mock = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) loc.isMock else @Suppress("DEPRECATION") loc.isFromMockProvider
        if (mock) { rejectedMock++; return }
        val alt = when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE && loc.hasMslAltitude() -> loc.mslAltitudeMeters
            loc.hasAltitude() -> loc.altitude
            else -> null
        }
        val fix = GpsFix(
            utcMillis = loc.time,
            latitude = loc.latitude,
            longitude = loc.longitude,
            altitudeM = alt,
            speedMps = if (loc.hasSpeed()) loc.speed.toDouble() else null,
            bearingDeg = if (loc.hasBearing()) loc.bearing.toDouble() else null,
            horizontalAccuracyM = if (loc.hasAccuracy()) loc.accuracy.toDouble() else null,
            satellites = satsUsed,
            receivedElapsedMillis = loc.elapsedRealtimeNanos / 1_000_000,
        )
        _status.update {
            it.copy(lastFix = fix, quality = GpsStatus.qualityOf(fix, SystemClock.elapsedRealtime(), staleAfterMs()))
        }
        _fixes.tryEmit(fix)
    }
}
