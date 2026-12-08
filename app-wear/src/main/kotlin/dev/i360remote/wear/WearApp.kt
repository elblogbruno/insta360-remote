package dev.i360remote.wear

import android.app.Application
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Intent
import android.os.Vibrator
import android.os.VibrationEffect
import androidx.wear.ongoing.OngoingActivity
import androidx.wear.ongoing.Status
import androidx.wear.tiles.TileService
import androidx.wear.watchface.complications.datasource.ComplicationDataSourceUpdateRequester
import dev.i360remote.domain.ConnectionState
import dev.i360remote.runtime.AppGraph
import dev.i360remote.runtime.CameraForegroundService
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

class WearApp : Application() {
    override fun onCreate() {
        super.onCreate()
        val graph = AppGraph.get(this, isWatch = true)

        // Ongoing Activity: la sesión aparece en la esfera y en el lanzador mientras dura.
        CameraForegroundService.decorator = { ctx, builder, st ->
            val touch = PendingIntent.getActivity(ctx, 0, Intent(ctx, WearActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
            val text = if (st.isRecording) "REC" else CameraForegroundService.stateText(st)
            OngoingActivity.Builder(ctx, CameraForegroundService.ID, builder)
                .setStaticIcon(android.R.drawable.presence_video_online)
                .setTouchIntent(touch)
                .setStatus(Status.Builder().addTemplate(text).build())
                .build()
                .apply(ctx)
        }

        val vibrator = getSystemService(Vibrator::class.java)
        graph.scope.launch {
            graph.session.state.map { it.connection }.distinctUntilChanged().collect { c ->
                if (graph.settings.value.vibration) when (c) {
                    // Patrones distintos: empieza a grabar (largo), para (doble), se pierde el enlace (triple).
                    ConnectionState.RECORDING -> vibrator?.vibrate(VibrationEffect.createOneShot(400, VibrationEffect.DEFAULT_AMPLITUDE))
                    ConnectionState.READY -> vibrator?.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 120, 100, 120), -1))
                    ConnectionState.RECONNECTING -> vibrator?.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 80, 80, 80, 80, 80), -1))
                    else -> Unit
                }
                TileService.getUpdater(this@WearApp).requestUpdate(CameraTileService::class.java)
                ComplicationDataSourceUpdateRequester.create(this@WearApp, ComponentName(this@WearApp, CameraComplicationService::class.java))
                    .requestUpdateAll()
            }
        }
        graph.scope.launch {
            graph.session.state.map { it.lastResult }.distinctUntilChanged().collect { r ->
                if (r != null && graph.settings.value.vibration && (r.contains("rechazado") || r.contains("sin confirmar"))) {
                    vibrator?.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 300, 150, 300), -1))
                }
            }
        }
    }
}
