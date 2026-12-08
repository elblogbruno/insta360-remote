package dev.i360remote.mobile

import android.os.SystemClock
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.BatteryStd
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.BluetoothConnected
import androidx.compose.material.icons.rounded.BluetoothDisabled
import androidx.compose.material.icons.rounded.Camera
import androidx.compose.material.icons.rounded.FilterHdr
import androidx.compose.material.icons.rounded.GpsFixed
import androidx.compose.material.icons.rounded.GpsNotFixed
import androidx.compose.material.icons.rounded.GpsOff
import androidx.compose.material.icons.rounded.HdrOn
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SdStorage
import androidx.compose.material.icons.rounded.SignalCellularAlt
import androidx.compose.material.icons.rounded.SlowMotionVideo
import androidx.compose.material.icons.rounded.Timelapse
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.i360remote.domain.CameraCommand
import dev.i360remote.domain.CameraStatus
import dev.i360remote.domain.ConnectionState
import dev.i360remote.domain.GpsQuality
import dev.i360remote.domain.Lens
import dev.i360remote.domain.TransportKind
import dev.i360remote.domain.X3Resolutions
import dev.i360remote.runtime.AppGraph
import dev.i360remote.runtime.CameraForegroundService
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale

fun hms(sec: Long?) = sec?.let { "%02d:%02d:%02d".format(it / 3600, it / 60 % 60, it % 60) } ?: "--:--:--"
fun gb(bytes: Long?) = bytes?.let { "%.1f GB".format(Locale.US, it / 1e9) } ?: "—"

fun gpsLabel(q: GpsQuality) = when (q) {
    GpsQuality.NO_PERMISSION -> "Sin permiso"
    GpsQuality.DISABLED -> "Apagado"
    GpsQuality.SEARCHING -> "Buscando"
    GpsQuality.POOR -> "Débil"
    GpsQuality.GOOD -> "Bueno"
    GpsQuality.EXCELLENT -> "Óptimo"
    GpsQuality.STALE -> "Sin señal"
}

fun gpsColor(q: GpsQuality) = when (q) {
    GpsQuality.GOOD, GpsQuality.EXCELLENT -> SignalGreen
    GpsQuality.POOR, GpsQuality.SEARCHING -> SimAmber
    else -> Color(0xFFFF6B6B)
}

private data class MobileCaptureMode(
    val label: String,
    val isPhoto: Boolean,
    val subMode: Int,
    val icon: ImageVector,
    val accent: Color,
) {
    fun toCommand(): CameraCommand =
        if (isPhoto) CameraCommand.SetPhotoSubMode(subMode) else CameraCommand.SetVideoSubMode(subMode)
}

private val MOBILE_MODES = listOf(
    MobileCaptureMode("Vídeo", false, 0, Icons.Rounded.Videocam, RecRed),
    MobileCaptureMode("HDR", false, 3, Icons.Rounded.HdrOn, Color(0xFFFF7043)),
    MobileCaptureMode("Timelapse", false, 2, Icons.Rounded.Timelapse, SimAmber),
    MobileCaptureMode("Bullet", false, 1, Icons.Rounded.SlowMotionVideo, Color(0xFFCE93D8)),
    MobileCaptureMode("Foto", true, 0, Icons.Rounded.PhotoCamera, PhotoCyan),
    MobileCaptureMode("Foto HDR", true, 1, Icons.Rounded.FilterHdr, Color(0xFF26C6DA)),
    MobileCaptureMode("Noche", true, 4, Icons.Rounded.Bedtime, Color(0xFF9575CD)),
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CameraScreen(
    graph: AppGraph,
    modifier: Modifier,
    onGoToDevices: () -> Unit = {},
    onRequestAudioPermission: () -> Unit = {},
    isPro: Boolean = true,
    onRequirePro: (String) -> Unit = {},
) {
    val st by graph.session.state.collectAsStateWithLifecycle()
    val gps by graph.gps.status.collectAsStateWithLifecycle()
    val stream by graph.streamer.stats.collectAsStateWithLifecycle()
    val settings by graph.settings.collectAsStateWithLifecycle()
    val transport by graph.session.transport.collectAsStateWithLifecycle()
    val audio by graph.audioRecorder.state.collectAsStateWithLifecycle()
    val mics by graph.audioRecorder.mics.collectAsStateWithLifecycle()

    val audioActive = isPro && settings.recordAudio
    DisposableEffect(audioActive, settings.preferredMicId) {
        if (audioActive && graph.audioRecorder.hasPermission()) {
            graph.audioRecorder.startMonitor(settings.preferredMicId)
        } else {
            graph.audioRecorder.stopMonitor()
        }
        onDispose { graph.audioRecorder.stopMonitor() }
    }
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    var now by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    LaunchedEffect(Unit) { while (true) { now = SystemClock.elapsedRealtime(); delay(500) } }

    val t = st.telemetry
    val caps = transport?.capabilities
    val target = st.target ?: settings.lastCamera
    fun send(c: CameraCommand) = scope.launch { graph.command(c) }

    var countdownRemaining by remember { mutableIntStateOf(0) }
    var countdownJob by remember { mutableStateOf<Job?>(null) }
    DisposableEffect(Unit) { onDispose { countdownJob?.cancel() } }

    fun cancelCountdown() {
        countdownJob?.cancel()
        countdownJob = null
        countdownRemaining = 0
    }

    fun triggerPhoto() {
        if (countdownJob?.isActive == true) {
            cancelCountdown()
            return
        }
        val secs = t.selfTimerSeconds ?: 0
        if (secs <= 0) {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            send(CameraCommand.TakePhoto())
            return
        }
        countdownJob = scope.launch {
            try {
                for (rem in secs downTo 1) {
                    countdownRemaining = rem
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    delay(1_000)
                }
                countdownRemaining = 0
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                graph.command(CameraCommand.TakePhoto())
            } finally {
                countdownRemaining = 0
                countdownJob = null
            }
        }
    }

    val connColor = when {
        st.isRecording -> RecRed
        st.canCommand -> SignalGreen
        st.connection == ConnectionState.DISCONNECTED -> MaterialTheme.colorScheme.outline
        st.connection == ConnectionState.ERROR -> MaterialTheme.colorScheme.error
        else -> SimAmber
    }
    val disconnected = st.connection == ConnectionState.DISCONNECTED || st.connection == ConnectionState.ERROR
    val isPhotoMode = t.mode?.isPhoto == true

    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(top = 8.dp, bottom = 24.dp),
    ) {
        SimulationBanner(st)

        // 1. Cabecera compacta de conexión y cámara
        Surface(
            color = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(22.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Surface(
                            color = connColor.copy(alpha = 0.14f),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.size(44.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = when {
                                        st.canCommand -> Icons.Rounded.BluetoothConnected
                                        disconnected -> Icons.Rounded.BluetoothDisabled
                                        else -> Icons.Rounded.Bluetooth
                                    },
                                    contentDescription = null,
                                    tint = connColor,
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                        }
                        Column {
                            Text(
                                text = target?.name ?: "Sin cámara",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = transportLabel(st.transport ?: settings.transport),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    StatusPill(text = CameraForegroundService.stateText(st), color = connColor)
                }

                st.lastError?.let { err ->
                    Text(err, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
                if (disconnected && st.lastError == null && st.lastResult != null) {
                    Text(st.lastResult!!, style = MaterialTheme.typography.bodySmall, color = PhotoCyan)
                }

                if (target == null && settings.transport == TransportKind.GPS_REMOTE && disconnected) {
                    Button(
                        onClick = { graph.connect(dev.i360remote.domain.CameraTarget("00:00:00:00:00:00", "GPS Remote")) },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Icon(Icons.Rounded.Bluetooth, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Anunciar como GPS Remote")
                    }
                } else if (target == null) {
                    FilledTonalButton(
                        onClick = onGoToDevices,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Icon(Icons.Rounded.Bluetooth, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Añadir cámara en Equipos")
                    }
                } else if (disconnected) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        Button(
                            onClick = { graph.connect(target) },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(14.dp),
                        ) {
                            Icon(Icons.Rounded.Bluetooth, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Conectar")
                        }
                        FilledTonalButton(
                            onClick = {
                                if (!isPro) {
                                    onRequirePro("Wake-on-BLE")
                                } else {
                                    scope.launch { graph.wake(target) }
                                }
                            },
                            shape = RoundedCornerShape(14.dp),
                        ) {
                            Icon(Icons.Rounded.PowerSettingsNew, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (isPro) "Encender" else "Encender · PRO")
                        }
                    }
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = { graph.disconnect() },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(14.dp),
                        ) {
                            Icon(Icons.Rounded.LinkOff, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Desconectar")
                        }
                        if (caps?.statusQueries == true) {
                            FilledTonalIconButton(
                                onClick = { send(CameraCommand.RefreshStatus) },
                                enabled = st.canCommand && st.pendingCommand == null,
                            ) {
                                Icon(Icons.Rounded.Refresh, contentDescription = "Actualizar estado")
                            }
                        }
                    }
                }
            }
        }

        // 2. Panel principal de disparo (Hero Shutter Deck)
        Surface(
            color = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(24.dp),
            border = BorderStroke(
                width = if (st.isRecording) 1.5.dp else 1.dp,
                color = if (st.isRecording) RecRed.copy(alpha = 0.6f) else MaterialTheme.colorScheme.outlineVariant,
            ),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(vertical = 20.dp, horizontal = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                // Cronómetro + indicador REC pulsante
                RecordingTimerHeader(
                    isRecording = st.isRecording,
                    seconds = st.recordingSeconds(now),
                    modeLabel = t.mode?.label ?: t.remoteDisplay,
                )

                // Selector rápido de modo horizontal (cuando el transporte soporta ajustes)
                if (caps?.settings == true) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        MOBILE_MODES.forEach { m ->
                            val selected = if (m.isPhoto) {
                                t.mode?.isPhoto == true && t.mode?.photoSubMode == m.subMode
                            } else {
                                t.mode?.isVideo == true && t.mode?.videoSubMode == m.subMode
                            }
                            ModePillChip(
                                mode = m,
                                selected = selected,
                                enabled = st.canCommand && !st.isRecording && st.pendingCommand == null,
                                onClick = { send(m.toCommand()) },
                            )
                        }
                    }
                }

                // Fila del disparador concéntrico + acción secundaria rápida
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(24.dp),
                ) {
                    // Botón rápido de Foto (respeta el temporizador; tocar de nuevo cancela la cuenta atrás)
                    FilledTonalIconButton(
                        onClick = { triggerPhoto() },
                        enabled = st.canCommand && !st.isRecording && st.pendingCommand == null,
                        modifier = Modifier.size(52.dp),
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = if (countdownRemaining > 0) SimAmber.copy(alpha = 0.22f) else MaterialTheme.colorScheme.surfaceVariant,
                            contentColor = if (countdownRemaining > 0) SimAmber else MaterialTheme.colorScheme.onSurface,
                        ),
                    ) {
                        Icon(Icons.Rounded.PhotoCamera, contentDescription = "Hacer foto", modifier = Modifier.size(22.dp))
                    }

                    MobileShutterButton(
                        enabled = st.canCommand && st.pendingCommand == null,
                        isRecording = st.isRecording,
                        isPhoto = isPhotoMode && !st.isRecording,
                        busy = st.pendingCommand != null,
                        countdown = countdownRemaining,
                        onClick = {
                            if (countdownRemaining > 0) {
                                cancelCountdown()
                                return@MobileShutterButton
                            }
                            when {
                                st.isRecording -> {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    send(CameraCommand.StopRecording)
                                }
                                isPhotoMode -> triggerPhoto()
                                else -> {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    send(CameraCommand.StartRecording)
                                }
                            }
                        },
                    )

                    // Botón rápido derecho: cambiar modo (GPS Remote), refrescar (X3 directo) o apagar (X4/X5)
                    val supportsBe80PowerOff = caps?.powerOff == true &&
                        !(st.target?.model == "X3" && st.transport == TransportKind.DIRECT_BLE)
                    if (caps != null && !caps.settings) {
                        FilledTonalIconButton(
                            onClick = { send(CameraCommand.CycleMode) },
                            enabled = st.canCommand && st.pendingCommand == null,
                            modifier = Modifier.size(52.dp),
                            colors = IconButtonDefaults.filledTonalIconButtonColors(
                                containerColor = MaterialTheme.colorScheme.surfaceVariant,
                            ),
                        ) {
                            Icon(Icons.Rounded.Tune, contentDescription = "Cambiar modo", modifier = Modifier.size(22.dp))
                        }
                    } else if (supportsBe80PowerOff) {
                        FilledTonalIconButton(
                            onClick = { send(CameraCommand.PowerOff) },
                            enabled = st.canCommand && !st.isRecording && st.pendingCommand == null,
                            modifier = Modifier.size(52.dp),
                            colors = IconButtonDefaults.filledTonalIconButtonColors(
                                containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                contentColor = MaterialTheme.colorScheme.error,
                            ),
                        ) {
                            Icon(Icons.Rounded.PowerSettingsNew, contentDescription = "Apagar cámara", modifier = Modifier.size(22.dp))
                        }
                    } else {
                        FilledTonalIconButton(
                            onClick = { send(CameraCommand.RefreshStatus) },
                            enabled = st.canCommand && st.pendingCommand == null,
                            modifier = Modifier.size(52.dp),
                            colors = IconButtonDefaults.filledTonalIconButtonColors(
                                containerColor = MaterialTheme.colorScheme.surfaceVariant,
                            ),
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = "Actualizar estado", modifier = Modifier.size(22.dp))
                        }
                    }
                }

                // Vúmetro compacto en el propio panel de disparo cuando el audio sincronizado está activo
                if (audioActive) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Box(Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                            MicLevelMeter(
                                level = audio.amplitude,
                                micName = audio.activeMicName ?: mics.firstOrNull { it.id == settings.preferredMicId }?.label ?: "Automático",
                                isRecording = audio.recording,
                                hasPermission = graph.audioRecorder.hasPermission(),
                                onGrantPermission = onRequestAudioPermission,
                            )
                        }
                    }
                }

                // Estado del último comando / aviso
                when {
                    st.pendingCommand != null -> Text(
                        "Enviando ${st.pendingCommand}…",
                        style = MaterialTheme.typography.bodySmall,
                        color = SimAmber,
                    )
                    t.recording == null && st.canCommand -> Text(
                        "Estado de grabación sin confirmar",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                    st.lastResult != null -> Text(
                        st.lastResult!!,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        // 3. Ajustes rápidos de captura (justo debajo del disparador para acceso inmediato)
        if (caps?.settings == true) {
            val summary = listOfNotNull(
                t.videoResolution?.let { X3Resolutions.label(it) },
                t.selfTimerSeconds?.takeIf { it > 0 }?.let { "${it}s" },
            ).joinToString(" · ")
            SectionCard(
                title = "Ajustes de captura",
                icon = Icons.Rounded.Tune,
                trailing = {
                    if (summary.isNotEmpty()) StatusPill(text = summary, color = BrandBlue, showDot = false)
                },
            ) {
                Text("Resolución (vídeo 360)", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    X3Resolutions.VIDEO.forEach { (v, n) ->
                        FilterChip(
                            selected = t.videoResolution == v,
                            onClick = { send(CameraCommand.SetVideoResolution(v)) },
                            label = { Text(n) },
                            enabled = st.canCommand && !st.isRecording && st.pendingCommand == null,
                        )
                    }
                }
                Text("Temporizador de foto", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(0, 3, 5, 10).forEach { s ->
                        FilterChip(
                            selected = t.selfTimerSeconds == s,
                            onClick = { send(CameraCommand.SetSelfTimer(s)) },
                            label = { Text(if (s == 0) "Off" else "$s s") },
                            enabled = st.canCommand && !st.isRecording && st.pendingCommand == null,
                        )
                    }
                }
                if (st.target?.model in setOf("X4", "X5")) {
                    Text("Lente", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(Lens.DUAL_360 to "360°", Lens.FRONT to "Frontal", Lens.REAR to "Trasera").forEach { (l, n) ->
                            FilterChip(
                                selected = t.mode?.lens == l,
                                onClick = { send(CameraCommand.SetLens(l)) },
                                label = { Text(n) },
                                enabled = st.canCommand && !st.isRecording && st.pendingCommand == null,
                            )
                        }
                    }
                }
            }
        }

        // 4. Cuadrícula de telemetría de la cámara (2x2)
        SectionCard(title = "Cámara", icon = Icons.Rounded.Camera) {
            val batLow = (t.batteryPercent ?: 100) <= 15
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                MetricTile(
                    label = "Batería",
                    value = t.batteryPercent?.let { "$it%" } ?: "—",
                    subtitle = if (t.charging == true) "Cargando" else t.firmware?.let { "FW $it" },
                    icon = if (t.charging == true) Icons.Rounded.BatteryChargingFull else Icons.Rounded.BatteryStd,
                    accent = if (batLow) RecRed else SignalGreen,
                    modifier = Modifier.weight(1f),
                )
                MetricTile(
                    label = "Almacenamiento",
                    value = gb(t.storageFreeBytes),
                    subtitle = t.storageTotalBytes?.let { "de ${gb(it)}" },
                    icon = Icons.Rounded.SdStorage,
                    accent = PhotoCyan,
                    modifier = Modifier.weight(1f),
                )
            }
            if (t.storageFreeBytes != null && t.storageTotalBytes != null && t.storageTotalBytes!! > 0) {
                val usedFraction = (1.0 - t.storageFreeBytes!!.toDouble() / t.storageTotalBytes!!.toDouble()).toFloat().coerceIn(0f, 1f)
                LinearProgressIndicator(
                    progress = { usedFraction },
                    modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(50)),
                    color = if (usedFraction > 0.9f) RecRed else PhotoCyan,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                MetricTile(
                    label = "Resolución",
                    value = X3Resolutions.label(t.videoResolution),
                    subtitle = t.mode?.label ?: t.remoteDisplay,
                    icon = Icons.Rounded.Videocam,
                    accent = BrandBlue,
                    modifier = Modifier.weight(1f),
                )
                MetricTile(
                    label = "Señal Bluetooth",
                    value = t.rssi?.let { "$it dBm" } ?: "—",
                    subtitle = t.mode?.lens?.let {
                        when (it) {
                            Lens.DUAL_360 -> "Lente 360°"
                            Lens.FRONT -> "Lente frontal"
                            Lens.REAR -> "Lente trasera"
                        }
                    },
                    icon = Icons.Rounded.SignalCellularAlt,
                    accent = Color(0xFFA78BFA),
                    modifier = Modifier.weight(1f),
                )
            }
        }

        // 4. Tarjeta de GPS y streaming a la cámara
        val gColor = gpsColor(gps.quality)
        val gIcon = when (gps.quality) {
            GpsQuality.GOOD, GpsQuality.EXCELLENT -> Icons.Rounded.GpsFixed
            GpsQuality.POOR, GpsQuality.SEARCHING -> Icons.Rounded.GpsNotFixed
            else -> Icons.Rounded.GpsOff
        }
        SectionCard(
            title = "GPS",
            icon = gIcon,
            trailing = { StatusPill(text = gpsLabel(gps.quality), color = gColor) },
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                MetricTile(
                    label = "Satélites",
                    value = "${gps.satellitesUsed ?: "—"} / ${gps.satellitesVisible ?: "—"}",
                    subtitle = gps.lastFix?.horizontalAccuracyM?.let { "Precisión ±%.0f m".format(Locale.US, it) },
                    icon = Icons.Rounded.GpsFixed,
                    accent = gColor,
                    modifier = Modifier.weight(1f),
                )
                MetricTile(
                    label = "Envío a cámara",
                    value = if (stream.active) "%.1f Hz".format(Locale.US, stream.rateHz) else "Inactivo",
                    subtitle = if (stream.sent > 0) "${stream.sent} env. · ${stream.failed} err." else "Esperando grabación",
                    icon = Icons.Rounded.Bluetooth,
                    accent = if (stream.active) SignalGreen else MaterialTheme.colorScheme.outline,
                    modifier = Modifier.weight(1f),
                )
            }
            gps.lastFix?.let { f ->
                KV("Coordenadas", "%.5f, %.5f".format(Locale.US, f.latitude, f.longitude))
            }
        }

        // 4b. Audio sincronizado (micrófono del móvil o externo)
        SectionCard(
            title = "Audio sincronizado",
            icon = if (audioActive) Icons.Rounded.Mic else Icons.Rounded.MicOff,
            trailing = {
                if (!isPro) {
                    StatusPill(text = "PRO", color = SimAmber, showDot = false)
                } else {
                    StatusPill(
                        text = when {
                            audio.recording -> "Grabando"
                            audioActive -> "Listo"
                            else -> "Off"
                        },
                        color = when {
                            audio.recording -> RecRed
                            audioActive -> SignalGreen
                            else -> MaterialTheme.colorScheme.outline
                        },
                    )
                }
            },
        ) {
            Toggle(
                label = "Grabar audio al iniciar vídeo",
                value = audioActive,
            ) { on ->
                if (on && !isPro) {
                    onRequirePro("Audio externo sincronizado")
                    return@Toggle
                }
                if (on && !graph.audioRecorder.hasPermission()) onRequestAudioPermission()
                scope.launch { graph.settingsStore.update { it.copy(recordAudio = on) } }
            }
            if (audioActive) {
                // Vúmetro en tiempo real (monitorización previa y durante la grabación)
                MicLevelMeter(
                    level = audio.amplitude,
                    micName = audio.activeMicName ?: mics.firstOrNull { it.id == settings.preferredMicId }?.label ?: "Automático",
                    isRecording = audio.recording,
                    hasPermission = graph.audioRecorder.hasPermission(),
                    onGrantPermission = onRequestAudioPermission,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("Micrófono", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        "Actualizar",
                        color = MaterialTheme.colorScheme.primary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.clickable { graph.audioRecorder.refreshMics() },
                    )
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = settings.preferredMicId == null,
                        onClick = { scope.launch { graph.settingsStore.update { it.copy(preferredMicId = null) } } },
                        label = { Text("Automático") },
                        enabled = !audio.recording,
                    )
                    mics.forEach { mic ->
                        FilterChip(
                            selected = settings.preferredMicId == mic.id,
                            onClick = { scope.launch { graph.settingsStore.update { it.copy(preferredMicId = mic.id) } } },
                            label = { Text(mic.label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            enabled = !audio.recording,
                        )
                    }
                }
                audio.error?.let { err ->
                    Text(err, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
}

@Composable
private fun RecordingTimerHeader(isRecording: Boolean, seconds: Long?, modeLabel: String?) {
    val infinite = rememberInfiniteTransition(label = "recPulse")
    val pulse by infinite.animateFloat(
        initialValue = 0.25f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(700, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "dotAlpha",
    )
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (isRecording) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(RecRed.copy(alpha = pulse)),
                )
            }
            Text(
                text = hms(seconds),
                fontSize = 36.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
                color = if (isRecording) RecRed else MaterialTheme.colorScheme.onSurface,
            )
        }
        if (!modeLabel.isNullOrBlank()) {
            Text(
                text = modeLabel,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun ModePillChip(
    mode: MobileCaptureMode,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(50),
        color = if (selected) mode.accent.copy(alpha = 0.18f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
        border = BorderStroke(
            width = 1.dp,
            color = if (selected) mode.accent else MaterialTheme.colorScheme.outlineVariant,
        ),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                imageVector = mode.icon,
                contentDescription = null,
                tint = if (selected) mode.accent else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(16.dp),
            )
            Text(
                text = mode.label,
                fontSize = 12.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                color = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun MobileShutterButton(
    enabled: Boolean,
    isRecording: Boolean,
    isPhoto: Boolean,
    busy: Boolean,
    countdown: Int = 0,
    onClick: () -> Unit,
) {
    val ringColor by animateColorAsState(
        targetValue = when {
            !enabled -> MaterialTheme.colorScheme.outlineVariant
            countdown > 0 -> SimAmber
            isRecording -> RecRed
            isPhoto -> PhotoCyan
            else -> RecRed.copy(alpha = 0.85f)
        },
        animationSpec = tween(220),
        label = "mobileShutterRing",
    )
    val fillColor by animateColorAsState(
        targetValue = when {
            !enabled -> MaterialTheme.colorScheme.surfaceVariant
            countdown > 0 -> SimAmber
            isRecording -> Color.White
            isPhoto -> Color.White
            else -> RecRed
        },
        animationSpec = tween(220),
        label = "mobileShutterFill",
    )

    Box(
        modifier = Modifier
            .size(104.dp)
            .clip(CircleShape)
            .border(width = 3.5.dp, color = ringColor, shape = CircleShape)
            .padding(7.dp)
            .clip(CircleShape)
            .background(fillColor)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        when {
            countdown > 0 -> Text(
                text = countdown.toString(),
                color = Color.Black,
                fontSize = 34.sp,
                fontWeight = FontWeight.ExtraBold,
                fontFamily = FontFamily.Monospace,
            )
            busy -> CircularProgressIndicator(
                modifier = Modifier.size(28.dp),
                strokeWidth = 3.dp,
                color = if (isRecording || isPhoto) Color.Black else Color.White,
            )
            isRecording -> Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(RecRed),
            )
            isPhoto -> Icon(
                imageVector = Icons.Rounded.PhotoCamera,
                contentDescription = "Hacer foto",
                tint = if (enabled) Color.Black else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(36.dp),
            )
            else -> Text(
                text = "REC",
                color = if (enabled) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 22.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 1.sp,
            )
        }
    }
}

@Composable
private fun MicLevelMeter(
    level: Float,
    micName: String,
    isRecording: Boolean,
    hasPermission: Boolean,
    onGrantPermission: () -> Unit,
) {
    if (!hasPermission) {
        FilledTonalButton(
            onClick = onGrantPermission,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
        ) {
            Icon(Icons.Rounded.Mic, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text("Conceder permiso de micrófono")
        }
        return
    }
    val segments = 24
    val lit = (level * segments).toInt().coerceIn(0, segments)
    val pct = (level * 100).toInt().coerceIn(0, 100)
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = if (isRecording) "REC · $micName" else "Nivel · $micName",
                fontSize = 11.sp,
                color = if (isRecording) RecRed else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = "$pct%",
                fontSize = 11.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.SemiBold,
                color = when {
                    pct >= 85 -> RecRed
                    pct >= 65 -> SimAmber
                    else -> SignalGreen
                },
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth().height(12.dp),
            horizontalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            for (i in 0 until segments) {
                val active = i < lit
                val segColor = when {
                    i >= (segments * 0.84f).toInt() -> RecRed
                    i >= (segments * 0.62f).toInt() -> SimAmber
                    else -> SignalGreen
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(12.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(if (active) segColor else MaterialTheme.colorScheme.surfaceVariant),
                )
            }
        }
    }
}

private fun transportLabel(kind: TransportKind) = when (kind) {
    TransportKind.DIRECT_BLE -> "Control directo BLE (BE80)"
    TransportKind.GPS_REMOTE -> "Emulación GPS Remote (CE80)"
    TransportKind.COMPANION -> "Companion"
    TransportKind.SIMULATED -> "Cámara simulada"
}
