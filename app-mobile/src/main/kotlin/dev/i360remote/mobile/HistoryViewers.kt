package dev.i360remote.mobile

import android.media.MediaPlayer
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Landscape
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Route
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import dev.i360remote.storage.SessionEntity
import dev.i360remote.storage.TrackPointEntity
import kotlinx.coroutines.delay
import java.io.File
import java.util.Locale
import kotlin.math.cos
import kotlin.math.max

/** Controlador ligero de reproducción para reproducir audios de sesiones dentro de Historial. */
class HistoryAudioPlayer {
    private var mp: MediaPlayer? = null
    var activeSessionId by mutableStateOf<Long?>(null)
        private set
    var isPlaying by mutableStateOf(false)
        private set
    var positionMs by mutableIntStateOf(0)
        private set
    var durationMs by mutableIntStateOf(0)
        private set

    fun toggle(sessionId: Long, file: File) {
        if (activeSessionId == sessionId && mp != null) {
            val player = mp!!
            if (player.isPlaying) {
                player.pause()
                isPlaying = false
            } else {
                player.start()
                isPlaying = true
            }
            return
        }
        stop()
        try {
            val player = MediaPlayer().apply {
                setDataSource(file.absolutePath)
                prepare()
                setOnCompletionListener {
                    this@HistoryAudioPlayer.isPlaying = false
                    positionMs = duration
                }
                start()
            }
            mp = player
            activeSessionId = sessionId
            durationMs = player.duration.coerceAtLeast(1)
            positionMs = 0
            isPlaying = true
        } catch (_: Exception) {
            stop()
        }
    }

    fun seekTo(ms: Int) {
        val player = mp ?: return
        runCatching {
            player.seekTo(ms.coerceIn(0, durationMs))
            positionMs = player.currentPosition
        }
    }

    fun poll() {
        val player = mp ?: return
        if (isPlaying) {
            positionMs = runCatching { player.currentPosition }.getOrDefault(positionMs)
        }
    }

    fun stop() {
        runCatching { mp?.stop() }
        runCatching { mp?.release() }
        mp = null
        activeSessionId = null
        isPlaying = false
        positionMs = 0
        durationMs = 0
    }
}

@Composable
fun rememberHistoryAudioPlayer(): HistoryAudioPlayer {
    val player = remember { HistoryAudioPlayer() }
    LaunchedEffect(player.isPlaying, player.activeSessionId) {
        while (player.isPlaying) {
            player.poll()
            delay(200)
        }
    }
    DisposableEffect(Unit) {
        onDispose { player.stop() }
    }
    return player
}

@Composable
fun InlineAudioPlayerRow(
    sessionId: Long,
    file: File,
    player: HistoryAudioPlayer,
    onShare: () -> Unit,
) {
    val isActive = player.activeSessionId == sessionId
    val playing = isActive && player.isPlaying
    val pos = if (isActive) player.positionMs else 0
    val dur = if (isActive) player.durationMs else 0

    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FilledTonalIconButton(
                onClick = { player.toggle(sessionId, file) },
                modifier = Modifier.size(36.dp),
                colors = IconButtonDefaults.filledTonalIconButtonColors(
                    containerColor = if (playing) RecRed else BrandBlue,
                    contentColor = Color.White,
                ),
            ) {
                Icon(
                    imageVector = if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = if (playing) "Pausar audio" else "Reproducir audio",
                    modifier = Modifier.size(20.dp),
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Audio sincronizado",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = if (isActive && dur > 0) "${msToMmSs(pos)} / ${msToMmSs(dur)}" else "${file.length() / 1024} KB",
                        fontSize = 10.sp,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (isActive && dur > 0) {
                    Slider(
                        value = pos.toFloat(),
                        onValueChange = { player.seekTo(it.toInt()) },
                        valueRange = 0f..dur.toFloat(),
                        modifier = Modifier.fillMaxWidth().height(24.dp),
                        colors = SliderDefaults.colors(
                            thumbColor = PhotoCyan,
                            activeTrackColor = PhotoCyan,
                        ),
                    )
                }
            }
            IconButton(onClick = onShare, modifier = Modifier.size(34.dp)) {
                Icon(Icons.Rounded.Share, contentDescription = "Compartir audio", modifier = Modifier.size(18.dp))
            }
        }
    }
}

private fun msToMmSs(ms: Int): String {
    val totalSec = (ms / 1000).coerceAtLeast(0)
    return "%02d:%02d".format(totalSec / 60, totalSec % 60)
}

// ---------------------------------------------------------------- Visor GPX integrado

@Composable
fun GpxViewerDialog(
    session: SessionEntity,
    points: List<TrackPointEntity>,
    onShareGpx: () -> Unit,
    onDismiss: () -> Unit,
) {
    val durationSec = session.endUtc?.let { (it - session.startUtc) / 1000 }
    val altitudes = points.mapNotNull { it.altitude }
    val minAlt = altitudes.minOrNull()
    val maxAlt = altitudes.maxOrNull()

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            color = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(24.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 24.dp),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // Cabecera
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.Map, contentDescription = null, tint = PhotoCyan, modifier = Modifier.size(20.dp))
                        Column {
                            Text("Ruta GPX · ${session.cameraName ?: "Insta360"}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text("${points.size} puntos GNSS", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Cerrar")
                    }
                }

                // Mapa vectorial 2D de la traza GPX
                Surface(
                    color = Color(0xFF0A0C10),
                    shape = RoundedCornerShape(18.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth().height(220.dp),
                ) {
                    if (points.isEmpty()) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text("Esta sesión no tiene puntos GPS registrados.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    } else {
                        GpxTrackCanvas(points = points, modifier = Modifier.fillMaxSize().padding(14.dp))
                    }
                }

                // Perfil de altitud si hay datos
                if (altitudes.size >= 2 && minAlt != null && maxAlt != null && maxAlt - minAlt > 0.5) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Perfil de altitud", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                "%.0f m – %.0f m".format(Locale.US, minAlt, maxAlt),
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace,
                                color = SimAmber,
                            )
                        }
                        Surface(
                            color = Color(0xFF0A0C10),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth().height(54.dp),
                        ) {
                            AltitudeSparkline(altitudes = altitudes, modifier = Modifier.fillMaxSize().padding(8.dp))
                        }
                    }
                }

                // Métricas resumen
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    MetricTile("Duración", hms(durationSec), Icons.Rounded.Timer, Modifier.weight(1f), accent = BrandBlue)
                    MetricTile("Distancia", "%.2f km".format(Locale.US, session.distanceM / 1000), Icons.Rounded.Route, Modifier.weight(1f), accent = SignalGreen)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    MetricTile("Vel. máx.", "%.1f km/h".format(Locale.US, session.maxSpeedMps * 3.6), Icons.Rounded.Speed, Modifier.weight(1f), accent = PhotoCyan)
                    MetricTile(
                        "Altitud máx.",
                        maxAlt?.let { "%.0f m".format(Locale.US, it) } ?: "—",
                        Icons.Rounded.Landscape,
                        Modifier.weight(1f),
                        accent = SimAmber,
                    )
                }

                points.firstOrNull()?.let { first ->
                    KV("Inicio", "%.5f, %.5f".format(Locale.US, first.lat, first.lon))
                }
                points.lastOrNull()?.takeIf { points.size > 1 }?.let { last ->
                    KV("Fin", "%.5f, %.5f".format(Locale.US, last.lat, last.lon))
                }

                Button(
                    onClick = onShareGpx,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Compartir archivo GPX")
                }
            }
        }
    }
}

@Composable
private fun GpxTrackCanvas(points: List<TrackPointEntity>, modifier: Modifier) {
    Canvas(modifier = modifier) {
        // Rejilla sutil
        val gridColor = Color(0xFF1F2430)
        for (i in 1..3) {
            val x = size.width * i / 4f
            val y = size.height * i / 4f
            drawLine(gridColor, Offset(x, 0f), Offset(x, size.height), strokeWidth = 1f)
            drawLine(gridColor, Offset(0f, y), Offset(size.width, y), strokeWidth = 1f)
        }

        if (points.size == 1) {
            drawCircle(SignalGreen, radius = 8.dp.toPx(), center = Offset(size.width / 2f, size.height / 2f))
            return@Canvas
        }

        val minLat = points.minOf { it.lat }
        val maxLat = points.maxOf { it.lat }
        val minLon = points.minOf { it.lon }
        val maxLon = points.maxOf { it.lon }
        val avgLatRad = Math.toRadians((minLat + maxLat) / 2.0)
        val lonScale = cos(avgLatRad).coerceAtLeast(0.1)

        val spanX = max((maxLon - minLon) * lonScale, 1e-6)
        val spanY = max(maxLat - minLat, 1e-6)
        val scale = minOf(size.width / spanX, size.height / spanY)
        val offsetX = (size.width - (spanX * scale).toFloat()) / 2f
        val offsetY = (size.height - (spanY * scale).toFloat()) / 2f

        fun project(p: TrackPointEntity): Offset {
            val x = offsetX + ((p.lon - minLon) * lonScale * scale).toFloat()
            val y = size.height - offsetY - ((p.lat - minLat) * scale).toFloat()
            return Offset(x, y)
        }

        val path = Path()
        points.forEachIndexed { idx, p ->
            val pt = project(p)
            if (idx == 0) path.moveTo(pt.x, pt.y) else path.lineTo(pt.x, pt.y)
        }

        // Halo exterior + traza nítida
        drawPath(path, color = PhotoCyan.copy(alpha = 0.25f), style = Stroke(width = 8.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawPath(path, color = PhotoCyan, style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))

        val startPt = project(points.first())
        val endPt = project(points.last())
        drawCircle(Color.Black, radius = 6.dp.toPx(), center = startPt)
        drawCircle(SignalGreen, radius = 4.5.dp.toPx(), center = startPt)
        drawCircle(Color.Black, radius = 6.dp.toPx(), center = endPt)
        drawCircle(RecRed, radius = 4.5.dp.toPx(), center = endPt)
    }
}

@Composable
private fun AltitudeSparkline(altitudes: List<Double>, modifier: Modifier) {
    Canvas(modifier = modifier) {
        val minA = altitudes.min()
        val maxA = altitudes.max()
        val span = max(maxA - minA, 1.0)
        val path = Path()
        altitudes.forEachIndexed { idx, a ->
            val x = size.width * idx / (altitudes.size - 1).coerceAtLeast(1)
            val y = size.height - ((a - minA) / span * size.height).toFloat()
            if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        drawPath(path, color = SimAmber, style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}
