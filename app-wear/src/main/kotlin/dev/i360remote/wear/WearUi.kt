package dev.i360remote.wear

import android.content.Context
import android.os.Build
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.material.icons.rounded.BatteryStd
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FilterHdr
import androidx.compose.material.icons.rounded.GpsFixed
import androidx.compose.material.icons.rounded.GpsNotFixed
import androidx.compose.material.icons.rounded.GpsOff
import androidx.compose.material.icons.rounded.HdrOn
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SlowMotionVideo
import androidx.compose.material.icons.rounded.Timelapse
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.rotary.onRotaryScrollEvent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.wear.compose.foundation.requestFocusOnHierarchyActive
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.ButtonDefaults
import androidx.wear.compose.material3.FilledTonalIconButton
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.IconButtonDefaults
import androidx.wear.compose.material3.Text
import dev.i360remote.domain.CameraCommand
import dev.i360remote.domain.CameraMode
import dev.i360remote.domain.CameraStatus
import dev.i360remote.domain.ConnectionState
import dev.i360remote.domain.GpsQuality
import dev.i360remote.domain.TransportKind
import dev.i360remote.runtime.AppGraph
import dev.i360remote.runtime.CameraForegroundService
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs

internal val RecRed = Color(0xFFFF3B30)
internal val PhotoCyan = Color(0xFF38BDF8)
internal val SurfaceDark = Color(0xFF1C1C1E)
internal val SurfaceMuted = Color(0xFF2C2C2E)
internal val SimAmber = Color(0xFFFFC107)

internal enum class WatchModeKind { VIDEO, PHOTO }

internal data class WatchCaptureMode(
    val id: String,
    val label: String,
    val kind: WatchModeKind,
    val subMode: Int,
    val icon: ImageVector,
    val accent: Color,
) {
    fun toCommand(): CameraCommand = when (kind) {
        WatchModeKind.VIDEO -> CameraCommand.SetVideoSubMode(subMode)
        WatchModeKind.PHOTO -> CameraCommand.SetPhotoSubMode(subMode)
    }
}

internal val WATCH_MODES = listOf(
    WatchCaptureMode("video", "Vídeo", WatchModeKind.VIDEO, 0, Icons.Rounded.Videocam, RecRed),
    WatchCaptureMode("video_hdr", "Vídeo HDR", WatchModeKind.VIDEO, 3, Icons.Rounded.HdrOn, Color(0xFFFF7043)),
    WatchCaptureMode("timelapse", "Timelapse", WatchModeKind.VIDEO, 2, Icons.Rounded.Timelapse, Color(0xFFFFB300)),
    WatchCaptureMode("bullet", "Bullet Time", WatchModeKind.VIDEO, 1, Icons.Rounded.SlowMotionVideo, Color(0xFFCE93D8)),
    WatchCaptureMode("photo", "Foto", WatchModeKind.PHOTO, 0, Icons.Rounded.PhotoCamera, PhotoCyan),
    WatchCaptureMode("photo_hdr", "Foto HDR", WatchModeKind.PHOTO, 1, Icons.Rounded.FilterHdr, Color(0xFF26C6DA)),
    WatchCaptureMode("night", "Noche", WatchModeKind.PHOTO, 4, Icons.Rounded.Bedtime, Color(0xFF9575CD)),
)

internal fun indexForCameraMode(mode: CameraMode?): Int? {
    if (mode == null) return null
    return when {
        mode.isPhoto -> WATCH_MODES.indexOfFirst { it.kind == WatchModeKind.PHOTO && it.subMode == mode.photoSubMode }.takeIf { it >= 0 }
        mode.isVideo -> WATCH_MODES.indexOfFirst { it.kind == WatchModeKind.VIDEO && it.subMode == mode.videoSubMode }.takeIf { it >= 0 }
        else -> null
    }
}

private fun performBezelTick(context: Context, fallback: () -> Unit) {
    val vibrator = context.getSystemService(Vibrator::class.java)
    if (vibrator != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        vibrator.vibrate(VibrationEffect.createPredefined(VibrationEffect.EFFECT_TICK))
    } else {
        fallback()
    }
}

@Composable
internal fun WatchMainScreen(
    graph: AppGraph,
    ambient: Boolean,
    isPro: Boolean = true,
    onRequirePro: () -> Unit = {},
    onTelemetry: () -> Unit,
    onSettings: () -> Unit,
) {
    val st by graph.session.state.collectAsStateWithLifecycle()
    val gps by graph.gps.status.collectAsStateWithLifecycle()
    val phone by graph.sync.remoteState.collectAsStateWithLifecycle()
    val settings by graph.settings.collectAsStateWithLifecycle()
    val transport by graph.session.transport.collectAsStateWithLifecycle()
    val caps = transport?.capabilities
    val supportsDirectModes = caps == null || caps.settings

    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current

    var now by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    LaunchedEffect(ambient) {
        while (true) {
            now = SystemClock.elapsedRealtime()
            delay(if (ambient) 10_000 else 500)
        }
    }

    val companion = st.transport == TransportKind.COMPANION
    val gpsQ = if (companion) phone?.gpsQuality ?: GpsQuality.DISABLED else gps.quality
    val secs = if (companion) phone?.recordingSeconds else st.recordingSeconds(now)

    // Estado del selector rotatorio de modo.
    var selectedIdx by remember { mutableIntStateOf(0) }
    var slideDirection by remember { mutableIntStateOf(1) }
    var lastUserChangeMs by remember { mutableLongStateOf(0L) }
    var pendingModeTarget by remember { mutableStateOf<WatchCaptureMode?>(null) }
    var modeSyncJob by remember { mutableStateOf<Job?>(null) }
    var lastCycleRemoteMs by remember { mutableLongStateOf(0L) }
    var countdownRemaining by remember { mutableIntStateOf(0) }
    var countdownJob by remember { mutableStateOf<Job?>(null) }
    DisposableEffect(Unit) { onDispose { countdownJob?.cancel() } }

    fun cancelCountdown() {
        countdownJob?.cancel()
        countdownJob = null
        countdownRemaining = 0
    }

    // Sincronizar con la telemetría de la cámara cuando el usuario no está girando el bisel.
    LaunchedEffect(st.telemetry.mode) {
        val reported = indexForCameraMode(st.telemetry.mode) ?: return@LaunchedEffect
        if (SystemClock.elapsedRealtime() - lastUserChangeMs > 1_200L && reported != selectedIdx) {
            selectedIdx = reported
        }
    }

    val activeMode = WATCH_MODES[selectedIdx]

    fun stepMode(delta: Int) {
        if (st.isRecording) return
        val nowMs = SystemClock.elapsedRealtime()
        if (settings.vibration) {
            performBezelTick(context) { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
        }

        if (!supportsDirectModes) {
            // Modo GPS Remote (CE80): el bisel pulsa el botón de modo de la cámara.
            if (st.canCommand && nowMs - lastCycleRemoteMs >= 350L) {
                lastCycleRemoteMs = nowMs
                scope.launch { graph.command(CameraCommand.CycleMode) }
            }
            return
        }

        val next = (selectedIdx + delta + WATCH_MODES.size) % WATCH_MODES.size
        slideDirection = if (delta >= 0) 1 else -1
        selectedIdx = next
        lastUserChangeMs = nowMs
        val targetMode = WATCH_MODES[next]
        pendingModeTarget = targetMode

        modeSyncJob?.cancel()
        if (st.canCommand) {
            modeSyncJob = scope.launch {
                delay(320)
                if (!graph.session.state.value.isRecording && graph.session.state.value.canCommand) {
                    graph.command(targetMode.toCommand())
                }
                pendingModeTarget = null
            }
        }
    }

    // Acumulador de eventos del bisel giratorio (Watch 4 táctil y Watch 4 Classic físico).
    var rotaryAccum by remember { mutableFloatStateOf(0f) }
    var lastRotaryStepMs by remember { mutableLongStateOf(0L) }
    val rotaryThresholdPx = remember(density) { with(density) { 24.dp.toPx() } }

    if (ambient) {
        AmbientWatchView(st = st, secs = secs, modeLabel = activeMode.label)
        return
    }

    val ringColor by animateColorAsState(
        targetValue = when {
            st.isRecording -> RecRed
            st.canCommand -> activeMode.accent
            st.connection == ConnectionState.CONNECTING ||
                st.connection == ConnectionState.DISCOVERING ||
                st.connection == ConnectionState.HANDSHAKING ||
                st.connection == ConnectionState.RECONNECTING -> SimAmber
            else -> Color(0xFF48484A)
        },
        animationSpec = tween(250),
        label = "ringColor",
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .requestFocusOnHierarchyActive()
            .onRotaryScrollEvent { ev ->
                val deltaPx = ev.verticalScrollPixels
                // Si cambia el sentido de giro, reiniciar el acumulador para respuesta inmediata.
                if (rotaryAccum != 0f && (rotaryAccum > 0f) != (deltaPx > 0f)) {
                    rotaryAccum = 0f
                }
                rotaryAccum += deltaPx
                val t = SystemClock.elapsedRealtime()
                if (abs(rotaryAccum) >= rotaryThresholdPx && t - lastRotaryStepMs >= 95L) {
                    val dir = if (rotaryAccum > 0f) 1 else -1
                    rotaryAccum = 0f
                    lastRotaryStepMs = t
                    stepMode(dir)
                }
                true
            }
            .focusable(),
        contentAlignment = Alignment.Center,
    ) {
        // Anillo perimetral vinculado al bisel del reloj.
        BezelModeRing(
            modeCount = WATCH_MODES.size,
            selectedIndex = selectedIdx,
            accentColor = ringColor,
            isRecording = st.isRecording,
            showModeSegments = st.canCommand && supportsDirectModes,
            isBusy = st.pendingCommand != null ||
                st.connection == ConnectionState.CONNECTING ||
                st.connection == ConnectionState.DISCOVERING ||
                st.connection == ConnectionState.HANDSHAKING ||
                st.connection == ConnectionState.RECONNECTING,
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = 24.dp, bottom = 10.dp, start = 14.dp, end = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            // 1. Barra superior compacta (estado + batería + GPS) debajo del TimeText.
            TopStatusRow(st = st, gpsQ = gpsQ)

            // 2. Selector de modo / cronómetro de grabación.
            if (st.canCommand) {
                if (st.isRecording) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = WearActivity.hms(secs),
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace,
                            color = RecRed,
                        )
                        Text(
                            text = st.telemetry.mode?.label ?: activeMode.label,
                            fontSize = 11.sp,
                            color = Color(0xFFB0B0B5),
                            maxLines = 1,
                        )
                    }
                } else {
                    ModeSelectorPill(
                        mode = activeMode,
                        remoteDisplay = if (!supportsDirectModes) st.telemetry.remoteDisplay else null,
                        direction = slideDirection,
                        onPrev = { stepMode(-1) },
                        onNext = { stepMode(1) },
                    )
                }
            } else {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = st.target?.name ?: phone?.cameraName ?: settings.lastCamera?.name ?: "Insta360",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = st.lastError ?: st.lastResult ?: CameraForegroundService.stateText(st),
                        fontSize = 11.sp,
                        color = when {
                            st.lastError != null -> Color(0xFFFF8A80)
                            st.lastResult != null -> PhotoCyan
                            else -> Color(0xFF9E9EA4)
                        },
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 12.dp),
                    )
                }
            }

            // 3. Botón principal central (Disparador o Conectar).
            if (st.canCommand) {
                val isPhoto = supportsDirectModes && activeMode.kind == WatchModeKind.PHOTO && !st.isRecording
                ShutterButton(
                    isRecording = st.isRecording,
                    isPhoto = isPhoto,
                    accent = activeMode.accent,
                    busy = st.pendingCommand != null,
                    countdown = countdownRemaining,
                    onClick = {
                        if (countdownRemaining > 0) {
                            cancelCountdown()
                            return@ShutterButton
                        }
                        val timerSecs = if (isPhoto) (st.telemetry.selfTimerSeconds ?: 0) else 0
                        if (isPhoto && timerSecs > 0) {
                            countdownJob = scope.launch {
                                try {
                                    // Si había un cambio de modo pendiente del bisel, aplicarlo antes de la cuenta atrás.
                                    val pending = pendingModeTarget
                                    if (pending != null && modeSyncJob?.isActive == true) {
                                        modeSyncJob?.cancel()
                                        pendingModeTarget = null
                                        graph.command(pending.toCommand())
                                    }
                                    for (rem in timerSecs downTo 1) {
                                        countdownRemaining = rem
                                        if (settings.vibration) {
                                            performBezelTick(context) { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
                                        }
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
                        } else {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            scope.launch {
                                // Si había un cambio de modo pendiente del bisel, aplicarlo antes de disparar.
                                val pending = pendingModeTarget
                                if (pending != null && modeSyncJob?.isActive == true) {
                                    modeSyncJob?.cancel()
                                    pendingModeTarget = null
                                    if (!st.isRecording) graph.command(pending.toCommand())
                                }
                                val cmd = when {
                                    st.isRecording -> CameraCommand.StopRecording
                                    isPhoto -> CameraCommand.TakePhoto()
                                    else -> CameraCommand.StartRecording
                                }
                                graph.command(cmd)
                            }
                        }
                    },
                )
            } else {
                val isCompanion = settings.connectionMode == dev.i360remote.domain.ConnectionMode.COMPANION
                val isGpsRemote = !isCompanion && settings.transport == TransportKind.GPS_REMOTE
                val saved = st.target ?: settings.lastCamera
                val canWake = saved != null || isCompanion
                DisconnectedCenterAction(
                    st = st,
                    hasSavedCamera = saved != null || isGpsRemote || isCompanion,
                    canWake = canWake,
                    isPro = isPro,
                    onConnect = {
                        when {
                            saved != null -> graph.connect(saved)
                            isCompanion -> graph.connect(dev.i360remote.domain.CameraTarget("00:00:00:00:00:00", "Teléfono"))
                            isGpsRemote -> graph.connect(dev.i360remote.domain.CameraTarget("00:00:00:00:00:00", "GPS Remote"))
                            else -> onSettings()
                        }
                    },
                    onWake = {
                        if (!isPro) {
                            onRequirePro()
                        } else {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            scope.launch { graph.wake(saved) }
                        }
                    },
                    onCancel = { graph.disconnect() },
                )
            }

            // 4. Botones inferiores curvos (Telemetría + Ajustes) sin recortarse en pantalla redonda.
            Row(
                horizontalArrangement = Arrangement.spacedBy(26.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FilledTonalIconButton(
                    onClick = onTelemetry,
                    modifier = Modifier.size(36.dp),
                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = SurfaceDark,
                        contentColor = Color(0xFFE5E5EA),
                    ),
                ) {
                    Icon(Icons.Rounded.Info, contentDescription = "Telemetría", modifier = Modifier.size(18.dp))
                }
                FilledTonalIconButton(
                    onClick = onSettings,
                    modifier = Modifier.size(36.dp),
                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = SurfaceDark,
                        contentColor = Color(0xFFE5E5EA),
                    ),
                ) {
                    Icon(Icons.Rounded.Settings, contentDescription = "Ajustes", modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}

@Composable
private fun BezelModeRing(
    modeCount: Int,
    selectedIndex: Int,
    accentColor: Color,
    isRecording: Boolean,
    showModeSegments: Boolean,
    isBusy: Boolean,
) {
    val infinite = rememberInfiniteTransition(label = "ring")
    val pulseAlpha by infinite.animateFloat(
        initialValue = 0.45f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(750, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "pulse",
    )
    val spinAngle by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(1100, easing = LinearEasing), RepeatMode.Restart),
        label = "spin",
    )

    // Arco superior-lateral (240° centrados en el borde inferior-lateral, dejando libre el TimeText arriba).
    // O un dial limpio de 220° desde 160° (izquierda-abajo) pasando por arriba? Mejor: 200° en los laterales y abajo,
    // dejando libre el hueco superior (240°..300°) donde Wear OS dibuja la hora (TimeText).
    val totalArc = 260f
    val startBase = 320f // Empieza arriba-derecha (50° a la derecha de las 12), da la vuelta por abajo hasta arriba-izquierda (220°).
    val stepSweep = totalArc / modeCount
    val targetCenter = startBase + stepSweep * selectedIndex + stepSweep / 2f
    val animatedCenter by animateFloatAsState(
        targetValue = targetCenter,
        animationSpec = tween(180, easing = FastOutSlowInEasing),
        label = "dialAngle",
    )

    Canvas(modifier = Modifier.fillMaxSize()) {
        val strokePx = 3.5.dp.toPx()
        val inset = 4.dp.toPx()
        val arcSize = Size(size.width - inset * 2, size.height - inset * 2)
        val topLeft = Offset(inset, inset)

        when {
            isRecording -> {
                drawArc(
                    color = RecRed.copy(alpha = pulseAlpha),
                    startAngle = 0f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokePx * 1.2f, cap = StrokeCap.Round),
                )
            }
            isBusy -> {
                drawArc(
                    color = Color(0xFF2C2C2E),
                    startAngle = 0f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokePx),
                )
                drawArc(
                    color = accentColor,
                    startAngle = spinAngle,
                    sweepAngle = 72f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokePx, cap = StrokeCap.Round),
                )
            }
            showModeSegments -> {
                val gap = 5f
                val segSweep = (stepSweep - gap).coerceAtLeast(6f)
                for (i in 0 until modeCount) {
                    val segStart = startBase + i * stepSweep + gap / 2f
                    drawArc(
                        color = Color(0xFF2C2C2E),
                        startAngle = segStart,
                        sweepAngle = segSweep,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = strokePx, cap = StrokeCap.Round),
                    )
                }
                // Segmento activo animado siguiendo el giro del bisel.
                drawArc(
                    color = accentColor,
                    startAngle = animatedCenter - segSweep / 2f,
                    sweepAngle = segSweep,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokePx * 1.3f, cap = StrokeCap.Round),
                )
            }
            else -> {
                drawArc(
                    color = Color(0xFF222224),
                    startAngle = startBase,
                    sweepAngle = totalArc,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokePx * 0.8f, cap = StrokeCap.Round),
                )
            }
        }
    }
}

@Composable
private fun TopStatusRow(st: CameraStatus, gpsQ: GpsQuality) {
    val dotColor = when {
        st.isRecording -> RecRed
        st.canCommand -> Color(0xFF34C759)
        st.connection == ConnectionState.DISCONNECTED || st.connection == ConnectionState.ERROR -> Color(0xFF636366)
        else -> SimAmber
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(dotColor),
        )
        if (st.simulated) {
            Text(
                text = "SIM",
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                color = Color.Black,
                modifier = Modifier
                    .clip(RoundedCornerShape(4.dp))
                    .background(SimAmber)
                    .padding(horizontal = 4.dp, vertical = 0.5.dp),
            )
        }
        st.telemetry.batteryPercent?.let { bat ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Rounded.BatteryStd,
                    contentDescription = null,
                    tint = if (bat <= 15) RecRed else Color(0xFFD1D1D6),
                    modifier = Modifier.size(12.dp),
                )
                Text(
                    text = "$bat%",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    color = if (bat <= 15) RecRed else Color(0xFFD1D1D6),
                )
            }
        }
        val gpsIcon = when (gpsQ) {
            GpsQuality.GOOD, GpsQuality.EXCELLENT -> Icons.Rounded.GpsFixed
            GpsQuality.POOR, GpsQuality.SEARCHING -> Icons.Rounded.GpsNotFixed
            else -> Icons.Rounded.GpsOff
        }
        Icon(
            imageVector = gpsIcon,
            contentDescription = "GPS",
            tint = WearActivity.gpsColor(gpsQ),
            modifier = Modifier.size(13.dp),
        )
    }
}

@Composable
private fun ModeSelectorPill(
    mode: WatchCaptureMode,
    remoteDisplay: String?,
    direction: Int,
    onPrev: () -> Unit,
    onNext: () -> Unit,
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(SurfaceDark)
            .border(1.dp, mode.accent.copy(alpha = 0.45f), RoundedCornerShape(50))
            .padding(horizontal = 4.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = Icons.Rounded.ChevronLeft,
            contentDescription = "Modo anterior",
            tint = Color(0xFF8E8E93),
            modifier = Modifier
                .size(18.dp)
                .clip(CircleShape)
                .clickable(onClick = onPrev),
        )
        Box(
            modifier = Modifier
                .clickable(onClick = onNext)
                .padding(horizontal = 4.dp),
            contentAlignment = Alignment.Center,
        ) {
            if (remoteDisplay != null) {
                Text(
                    text = remoteDisplay.ifBlank { "Modo mando" },
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                    maxLines = 1,
                )
            } else {
                AnimatedContent(
                    targetState = mode,
                    transitionSpec = {
                        val slideIn = slideInHorizontally(tween(170)) { w -> if (direction >= 0) w / 2 else -w / 2 } + fadeIn(tween(150))
                        val slideOut = slideOutHorizontally(tween(170)) { w -> if (direction >= 0) -w / 2 else w / 2 } + fadeOut(tween(130))
                        (slideIn togetherWith slideOut).using(SizeTransform(clip = false))
                    },
                    label = "modeLabel",
                ) { m ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            imageVector = m.icon,
                            contentDescription = null,
                            tint = m.accent,
                            modifier = Modifier.size(14.dp),
                        )
                        Text(
                            text = m.label,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
        Icon(
            imageVector = Icons.Rounded.ChevronRight,
            contentDescription = "Modo siguiente",
            tint = Color(0xFF8E8E93),
            modifier = Modifier
                .size(18.dp)
                .clip(CircleShape)
                .clickable(onClick = onNext),
        )
    }
}

@Composable
private fun ShutterButton(
    isRecording: Boolean,
    isPhoto: Boolean,
    accent: Color,
    busy: Boolean,
    countdown: Int = 0,
    onClick: () -> Unit,
) {
    val outerColor by animateColorAsState(
        targetValue = when {
            countdown > 0 -> SimAmber
            isRecording -> RecRed
            isPhoto -> Color.White
            else -> accent.copy(alpha = 0.85f)
        },
        animationSpec = tween(200),
        label = "shutterOuter",
    )
    val innerBg by animateColorAsState(
        targetValue = when {
            countdown > 0 -> SimAmber
            isRecording -> Color.White
            isPhoto -> Color.White
            else -> RecRed
        },
        animationSpec = tween(200),
        label = "shutterInner",
    )

    Box(
        modifier = Modifier
            .size(78.dp)
            .clip(CircleShape)
            .border(width = 3.dp, color = outerColor.copy(alpha = if (busy) 0.4f else 1f), shape = CircleShape)
            .padding(6.dp)
            .clip(CircleShape)
            .background(innerBg.copy(alpha = if (busy) 0.45f else 1f))
            .clickable(
                enabled = !busy,
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        when {
            countdown > 0 -> {
                Text(
                    text = countdown.toString(),
                    color = Color.Black,
                    fontWeight = FontWeight.ExtraBold,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 28.sp,
                )
            }
            isRecording -> {
                // Cuadrado redondeado rojo clásico de STOP.
                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(RecRed),
                )
            }
            isPhoto -> {
                Icon(
                    imageVector = Icons.Rounded.PhotoCamera,
                    contentDescription = "Hacer foto",
                    tint = Color.Black,
                    modifier = Modifier.size(30.dp),
                )
            }
            else -> {
                Text(
                    text = "REC",
                    color = Color.White,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 18.sp,
                    letterSpacing = 1.sp,
                )
            }
        }
    }
}

@Composable
private fun DisconnectedCenterAction(
    st: CameraStatus,
    hasSavedCamera: Boolean,
    canWake: Boolean,
    isPro: Boolean,
    onConnect: () -> Unit,
    onWake: () -> Unit,
    onCancel: () -> Unit,
) {
    val connecting = st.connection != ConnectionState.DISCONNECTED && st.connection != ConnectionState.ERROR
    if (connecting) {
        FilledTonalIconButton(
            onClick = onCancel,
            modifier = Modifier.size(64.dp),
            colors = IconButtonDefaults.filledTonalIconButtonColors(
                containerColor = SurfaceMuted,
                contentColor = Color.White,
            ),
        ) {
            Icon(Icons.Rounded.Close, contentDescription = "Cancelar conexión", modifier = Modifier.size(26.dp))
        }
    } else {
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Button(
                onClick = onConnect,
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (hasSavedCamera) Color(0xFF2563EB) else SurfaceMuted,
                    contentColor = Color.White,
                ),
                contentPadding = PaddingValues(horizontal = if (canWake) 14.dp else 18.dp, vertical = 10.dp),
                modifier = Modifier.height(48.dp),
            ) {
                Icon(
                    imageVector = if (hasSavedCamera) Icons.Rounded.Bluetooth else Icons.Rounded.Settings,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(5.dp))
                Text(
                    text = if (hasSavedCamera) "Conectar" else "Elegir cámara",
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.sp,
                )
            }
            if (canWake) {
                FilledTonalIconButton(
                    onClick = onWake,
                    modifier = Modifier.size(48.dp),
                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = if (isPro) Color(0xFF143521) else Color(0xFF3A2D0B),
                        contentColor = if (isPro) Color(0xFF34C759) else SimAmber,
                    ),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PowerSettingsNew,
                        contentDescription = if (isPro) "Encender cámara" else "Encender cámara (Pro)",
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun AmbientWatchView(st: CameraStatus, secs: Long?, modeLabel: String) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = if (st.isRecording) "REC ${WearActivity.hms(secs)}" else CameraForegroundService.stateText(st),
                color = if (st.isRecording) Color(0xFFB71C1C) else Color.Gray,
                fontSize = 18.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Medium,
            )
            Text(
                text = st.telemetry.mode?.label ?: modeLabel,
                color = Color.DarkGray,
                fontSize = 12.sp,
            )
            st.telemetry.batteryPercent?.let {
                Text("$it%", color = Color.DarkGray, fontSize = 12.sp)
            }
        }
    }
}
