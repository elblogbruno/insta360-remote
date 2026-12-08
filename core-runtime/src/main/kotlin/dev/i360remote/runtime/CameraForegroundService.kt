package dev.i360remote.runtime

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleService
import androidx.lifecycle.lifecycleScope
import dev.i360remote.domain.CameraCommand
import dev.i360remote.domain.CameraStatus
import dev.i360remote.domain.ConnectionState
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.launch

/**
 * Mantiene vivos BLE y GPS con la pantalla apagada mientras hay sesión. Tipo connectedDevice
 * siempre, y location solo si el permiso de ubicación precisa está concedido (sin ubicación en
 * segundo plano: el servicio lo inicia siempre una acción del usuario en primer plano).
 */
class CameraForegroundService : LifecycleService() {
    private val graph by lazy { AppGraph.existing() }

    override fun onCreate() {
        super.onCreate()
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CHANNEL, "Sesión de cámara", NotificationManager.IMPORTANCE_LOW))
        val hasLocation = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val hasMic = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
            graph.settings.value.recordAudio &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        val type = ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE or
            (if (hasLocation) ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION else 0) or
            (if (hasMic) ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE else 0)
        ServiceCompat.startForeground(this, ID, build(graph.session.state.value), type)

        lifecycleScope.launch {
            // Solo se re-publica si cambia lo que se ve: Android limita a ~5 actualizaciones/s.
            graph.session.state.distinctUntilChangedBy { Triple(it.connection, it.telemetry.batteryPercent, it.target) }.collect { st ->
                nm.notify(ID, build(st))
                if (st.connection == ConnectionState.DISCONNECTED || st.connection == ConnectionState.ERROR) {
                    // Pequeño margen por si es un traspaso o una reconexión inmediata.
                    delay(3_000)
                    val now = graph.session.state.value.connection
                    if (now == ConnectionState.DISCONNECTED || now == ConnectionState.ERROR) stopSelf()
                }
            }
        }
        lifecycleScope.launch {
            // Refresca el cronómetro de la notificación mientras graba.
            while (true) {
                delay(5_000)
                val st = graph.session.state.value
                if (st.isRecording) nm.notify(ID, build(st))
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        when (intent?.action) {
            ACTION_DISCONNECT -> graph.disconnect()
            ACTION_STOP_RECORDING -> lifecycleScope.launch { graph.command(CameraCommand.StopRecording) }
        }
        return START_NOT_STICKY
    }

    private fun action(action: String, title: String): NotificationCompat.Action {
        val pi = PendingIntent.getService(
            this, action.hashCode(), Intent(this, CameraForegroundService::class.java).setAction(action),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        return NotificationCompat.Action(0, title, pi)
    }

    private fun build(st: CameraStatus): Notification {
        val title = when {
            st.simulated -> "SIMULACIÓN — ${stateText(st)}"
            else -> "${st.target?.name ?: "Insta360"} — ${stateText(st)}"
        }
        val tel = st.telemetry
        val text = listOfNotNull(
            tel.batteryPercent?.let { "Batería $it%" },
            "GPS ${graph.gps.status.value.quality.name.lowercase()}",
            "Audio".takeIf { graph.audioRecorder.state.value.recording },
            "${graph.streamer.stats.value.sent} posiciones enviadas".takeIf { st.isRecording },
        ).joinToString(" · ")
        val b = NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.presence_video_online)
            .setContentTitle(title)
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
        packageManager.getLaunchIntentForPackage(packageName)?.let {
            b.setContentIntent(PendingIntent.getActivity(this, 0, it, PendingIntent.FLAG_IMMUTABLE))
        }
        st.recordingSeconds(SystemClock.elapsedRealtime())?.let { sec ->
            b.setUsesChronometer(true).setWhen(System.currentTimeMillis() - sec * 1000)
        }
        if (st.isRecording) b.addAction(action(ACTION_STOP_RECORDING, "Detener"))
        b.addAction(action(ACTION_DISCONNECT, "Desconectar"))
        decorator?.invoke(this, b, st)
        return b.build()
    }

    companion object {
        const val CHANNEL = "camera_session"
        const val ID = 360
        const val ACTION_DISCONNECT = "dev.i360remote.DISCONNECT"
        const val ACTION_STOP_RECORDING = "dev.i360remote.STOP_RECORDING"

        /** Permite al reloj añadir la Ongoing Activity a la notificación. */
        @Volatile var decorator: ((android.content.Context, NotificationCompat.Builder, CameraStatus) -> Unit)? = null

        fun stateText(st: CameraStatus): String = when (st.connection) {
            ConnectionState.DISCONNECTED -> "Desconectada"
            ConnectionState.ADVERTISING -> "Esperando a la cámara"
            ConnectionState.DISCOVERING -> "Buscando"
            ConnectionState.CONNECTING -> "Conectando"
            ConnectionState.HANDSHAKING -> "Negociando"
            ConnectionState.READY -> "Lista"
            ConnectionState.RECORDING -> "GRABANDO"
            ConnectionState.RECONNECTING -> "Reconectando (${st.reconnectAttempt})"
            ConnectionState.ERROR -> "Error"
        }
    }
}
