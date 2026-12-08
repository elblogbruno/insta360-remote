package dev.i360remote.mobile

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.BluetoothSearching
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.GpsFixed
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Landscape
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Route
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Watch
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.i360remote.bluetooth.ScannedCamera
import dev.i360remote.domain.CameraTarget
import dev.i360remote.domain.LogKind
import dev.i360remote.domain.TransportKind
import dev.i360remote.domain.Verification
import dev.i360remote.domain.X3FeatureMatrix
import dev.i360remote.runtime.AppGraph
import dev.i360remote.storage.TrackExporter
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val dateFmt = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm").withZone(ZoneId.systemDefault())
private val timeFmt = DateTimeFormatter.ofPattern("HH:mm:ss.SSS").withZone(ZoneId.systemDefault())

// ---------------------------------------------------------------- Actividad

@Composable
fun ActivityScreen(graph: AppGraph, modifier: Modifier) {
    val a by graph.activity.activity.collectAsStateWithLifecycle()
    val st by graph.session.state.collectAsStateWithLifecycle()
    val gps by graph.gps.status.collectAsStateWithLifecycle()
    val active = a.sessionId != null

    Column(
        modifier
            .verticalScroll(rememberScrollState())
            .padding(top = 8.dp, bottom = 24.dp),
    ) {
        SimulationBanner(st)

        SectionCard(
            title = if (active) "Sesión en curso #${a.sessionId}" else "Actividad GNSS",
            icon = Icons.Rounded.Route,
            trailing = {
                StatusPill(
                    text = if (active) "Grabando" else "En espera",
                    color = if (active) RecRed else MaterialTheme.colorScheme.outline,
                )
            },
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                MetricTile(
                    label = "Velocidad",
                    value = a.speedMps?.let { "%.1f km/h".format(Locale.US, it * 3.6) } ?: "0.0 km/h",
                    subtitle = "Máx %.1f km/h".format(Locale.US, a.maxSpeedMps * 3.6),
                    icon = Icons.Rounded.Speed,
                    accent = PhotoCyan,
                    modifier = Modifier.weight(1f),
                )
                MetricTile(
                    label = "Distancia",
                    value = "%.2f km".format(Locale.US, a.distanceM / 1000),
                    subtitle = "${a.points} puntos GPS",
                    icon = Icons.Rounded.Route,
                    accent = SignalGreen,
                    modifier = Modifier.weight(1f),
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                MetricTile(
                    label = "Duración",
                    value = hms(a.durationMs / 1000),
                    icon = Icons.Rounded.Timer,
                    accent = BrandBlue,
                    modifier = Modifier.weight(1f),
                )
                MetricTile(
                    label = "Altitud",
                    value = a.altitudeM?.let { "%.0f m".format(Locale.US, it) } ?: "—",
                    icon = Icons.Rounded.Landscape,
                    accent = SimAmber,
                    modifier = Modifier.weight(1f),
                )
            }
            Text(
                "La sesión empieza y termina automáticamente cuando la cámara confirma que graba o se detiene.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        SectionCard(
            title = "Última posición GNSS",
            icon = Icons.Rounded.MyLocation,
            trailing = { StatusPill(gpsLabel(gps.quality), gpsColor(gps.quality)) },
        ) {
            val f = gps.lastFix
            if (f == null) {
                Text(
                    "Sin posición fijada todavía. Conecta la cámara al aire libre para recibir señal GNSS.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                KV("Coordenadas", "%.6f, %.6f".format(Locale.US, f.latitude, f.longitude))
                KV("Altitud", f.altitudeM?.let { "%.1f m".format(Locale.US, it) } ?: "—")
                KV("Rumbo", f.bearingDeg?.let { "%.0f°".format(Locale.US, it) } ?: "—")
                KV("Precisión", f.horizontalAccuracyM?.let { "±%.1f m".format(Locale.US, it) } ?: "—")
                KV("Satélites", f.satellites?.toString() ?: "—")
                KV("Hora UTC", Instant.ofEpochMilli(f.utcMillis).toString())
            }
        }
    }
}

// ---------------------------------------------------------------- Historial

@Composable
fun HistoryScreen(
    graph: AppGraph,
    modifier: Modifier,
    share: (String, String, String) -> Unit,
    shareFile: (java.io.File, String) -> Unit = { _, _ -> },
    isPro: Boolean = true,
    onRequirePro: (String) -> Unit = {},
) {
    val dao = graph.database.dao()
    val sessions by dao.sessions().collectAsState(initial = emptyList())
    val scope = rememberCoroutineScope()
    val audioPlayer = rememberHistoryAudioPlayer()
    var gpxViewer by remember { mutableStateOf<Pair<dev.i360remote.storage.SessionEntity, List<dev.i360remote.storage.TrackPointEntity>>?>(null) }

    gpxViewer?.let { (session, pts) ->
        GpxViewerDialog(
            session = session,
            points = pts,
            onShareGpx = {
                if (!isPro) {
                    onRequirePro("Exportación GPX")
                } else {
                    share("sesion_${session.id}.gpx", "application/gpx+xml", TrackExporter.gpx(session, pts))
                }
            },
            onDismiss = { gpxViewer = null },
        )
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = 8.dp, bottom = 24.dp),
    ) {
        if (sessions.isEmpty()) {
            item {
                EmptyState(
                    icon = Icons.Rounded.History,
                    title = "Sin sesiones grabadas",
                    subtitle = "Tus recorridos GPS y audios sincronizados aparecerán aquí automáticamente cada vez que grabes con la Insta360.",
                )
            }
        }
        items(sessions, key = { it.id }) { s ->
            val durationSec = s.endUtc?.let { (it - s.startUtc) / 1000 }
            val audioFile = remember(s.id) { graph.audioRecorder.fileForSession(s.id) }
            SectionCard(
                title = s.cameraName ?: "Insta360",
                icon = Icons.Rounded.Route,
                trailing = {
                    Text(
                        dateFmt.format(Instant.ofEpochMilli(s.startUtc)),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                },
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    MetricTile("Duración", hms(durationSec), Icons.Rounded.Timer, Modifier.weight(1f), accent = BrandBlue)
                    MetricTile("Distancia", "%.2f km".format(Locale.US, s.distanceM / 1000), Icons.Rounded.Explore, Modifier.weight(1f), accent = SignalGreen)
                }
                if (audioFile != null) {
                    InlineAudioPlayerRow(
                        sessionId = s.id,
                        file = audioFile,
                        player = audioPlayer,
                        onShare = {
                            if (!isPro) {
                                onRequirePro("Audio externo sincronizado")
                            } else {
                                shareFile(audioFile, "audio/mp4")
                            }
                        },
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("${s.points} pts", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        val base = "sesion_${s.id}"
                        FilledTonalButton(
                            onClick = { scope.launch { gpxViewer = s to dao.points(s.id) } },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            shape = RoundedCornerShape(10.dp),
                        ) {
                            Icon(Icons.Rounded.Map, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Ver GPX", fontSize = 12.sp)
                        }
                        FilledTonalButton(
                            onClick = {
                                if (!isPro) {
                                    onRequirePro("Exportación GPX")
                                } else {
                                    scope.launch { share("$base.gpx", "application/gpx+xml", TrackExporter.gpx(s, dao.points(s.id))) }
                                }
                            },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            shape = RoundedCornerShape(10.dp),
                        ) {
                            Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("GPX", fontSize = 12.sp)
                        }
                        FilledTonalButton(
                            onClick = {
                                if (!isPro) {
                                    onRequirePro("Exportación CSV")
                                } else {
                                    scope.launch { share("$base.csv", "text/csv", TrackExporter.csv(dao.points(s.id))) }
                                }
                            },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            shape = RoundedCornerShape(10.dp),
                        ) {
                            Text("CSV", fontSize = 12.sp)
                        }
                        IconButton(
                            onClick = {
                                if (audioPlayer.activeSessionId == s.id) audioPlayer.stop()
                                scope.launch {
                                    graph.audioRecorder.deleteForSession(s.id)
                                    dao.delete(s.id)
                                }
                            },
                        ) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Borrar sesión", tint = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------- Dispositivos y ajustes

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DevicesScreen(
    graph: AppGraph,
    modifier: Modifier,
    requestPermissions: () -> Unit,
    requestAudioPermission: () -> Unit = {},
    onShowOnboarding: () -> Unit = {},
    proState: ProBillingState = ProBillingState(isPro = true),
    onOpenPaywall: (String?) -> Unit = {},
) {
    val context = LocalContext.current
    val settings by graph.settings.collectAsStateWithLifecycle()
    val mics by graph.audioRecorder.mics.collectAsStateWithLifecycle()
    val audio by graph.audioRecorder.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val found = remember { mutableStateListOf<ScannedCamera>() }
    var scanJob by remember { mutableStateOf<Job?>(null) }
    var scanError by remember { mutableStateOf<String?>(null) }
    var showMatrix by remember { mutableStateOf(false) }
    val support = remember(settings) { graph.bleSupport() }
    fun update(f: (dev.i360remote.storage.Settings) -> dev.i360remote.storage.Settings) = scope.launch { graph.settingsStore.update(f) }

    Column(
        modifier
            .verticalScroll(rememberScrollState())
            .padding(top = 8.dp, bottom = 24.dp),
    ) {
        // Buscar cámaras
        SectionCard(
            title = "Buscar cámaras",
            icon = Icons.AutoMirrored.Rounded.BluetoothSearching,
            trailing = {
                if (scanJob != null) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                }
            },
        ) {
            if (scanJob == null) {
                Button(
                    onClick = {
                        found.clear()
                        scanError = null
                        scanJob = scope.launch {
                            try {
                                graph.scanner.scan().collect { c -> if (found.none { it.address == c.address }) found += c }
                            } catch (e: Exception) {
                                scanError = e.message
                            } finally {
                                scanJob = null
                            }
                        }
                        scope.launch { delay(15_000); scanJob?.cancel() }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Icon(Icons.AutoMirrored.Rounded.BluetoothSearching, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Buscar cámaras cercanas")
                }
            } else {
                OutlinedButton(
                    onClick = { scanJob?.cancel() },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Icon(Icons.Rounded.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Detener búsqueda")
                }
            }

            scanError?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }

            found.forEach { c ->
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { scope.launch { graph.settingsStore.rememberCamera(CameraTarget(c.address, c.name)) } },
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(c.name, fontWeight = FontWeight.SemiBold)
                            Text("${c.rssi} dBm · ${c.address}", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        StatusPill("Añadir", BrandBlue, showDot = false)
                    }
                }
            }

            Text(
                "Enciende la cámara y activa su Bluetooth. Se reconocen por nombre (\"X3 XXXXXX\") o servicio BE80.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        // Cámaras conocidas
        SectionCard(title = "Cámaras guardadas", icon = Icons.Rounded.Devices) {
            if (settings.knownCameras.isEmpty()) {
                Text("Ninguna cámara guardada todavía.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            settings.knownCameras.forEach { c ->
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(start = 12.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(c.name, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                if (c == settings.lastCamera) {
                                    Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = SignalGreen, modifier = Modifier.size(14.dp))
                                }
                            }
                            Text(c.address, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        FilledTonalButton(
                            onClick = { graph.connect(c) },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            shape = RoundedCornerShape(10.dp),
                        ) { Text("Conectar", fontSize = 12.sp) }
                        IconButton(onClick = { scope.launch { graph.settingsStore.forgetCamera(c) } }) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Olvidar cámara", tint = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }
        }

        // Conexión
        SectionCard(title = "Conexión", icon = Icons.Rounded.Tune) {
            Text("Método de control", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(settings.transport == TransportKind.DIRECT_BLE, { update { it.copy(transport = TransportKind.DIRECT_BLE) } }, { Text("Directo (BE80)") })
                FilterChip(settings.transport == TransportKind.GPS_REMOTE, { update { it.copy(transport = TransportKind.GPS_REMOTE) } }, { Text("GPS Remote") }, enabled = support.advertising)
                FilterChip(settings.transport == TransportKind.SIMULATED, { update { it.copy(transport = TransportKind.SIMULATED) } }, { Text("Simulación") })
            }
            if (settings.transport == TransportKind.SIMULATED) {
                Text("Modo simulación activo: no se comunica con ninguna cámara real.", style = MaterialTheme.typography.bodySmall, color = SimAmber)
            }
            Toggle("Reconexión automática", settings.autoReconnect) { v -> update { it.copy(autoReconnect = v) } }
            Toggle("Sincronizar hora de la cámara", settings.syncCameraTime) { v -> update { it.copy(syncCameraTime = v) } }
            Toggle("Solicitar autorización (push)", settings.requestAuthorization) { v -> update { it.copy(requestAuthorization = v) } }
        }

        // Audio sincronizado
        SectionCard(
            title = "Audio sincronizado",
            icon = Icons.Rounded.Mic,
            trailing = {
                if (!proState.isPro) {
                    StatusPill("PRO", SimAmber, showDot = false)
                } else {
                    Text(
                        "Actualizar",
                        color = MaterialTheme.colorScheme.primary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.clickable { graph.audioRecorder.refreshMics() },
                    )
                }
            },
        ) {
            Toggle("Grabar audio del móvil al grabar vídeo", proState.isPro && settings.recordAudio) { on ->
                if (on && !proState.isPro) {
                    onOpenPaywall("Audio externo sincronizado")
                    return@Toggle
                }
                if (on && !graph.audioRecorder.hasPermission()) requestAudioPermission()
                update { it.copy(recordAudio = on) }
            }
            Text("Micrófono de entrada", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = settings.preferredMicId == null,
                    onClick = {
                        if (!proState.isPro) onOpenPaywall("Audio externo sincronizado")
                        else update { it.copy(preferredMicId = null) }
                    },
                    label = { Text("Automático") },
                    enabled = !audio.recording,
                )
                mics.forEach { mic ->
                    FilterChip(
                        selected = settings.preferredMicId == mic.id,
                        onClick = {
                            if (!proState.isPro) onOpenPaywall("Audio externo sincronizado")
                            else update { it.copy(preferredMicId = mic.id) }
                        },
                        label = { Text(mic.label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        enabled = !audio.recording,
                    )
                }
            }
            Text(
                "Graba en AAC 48 kHz (.m4a) y se guarda junto al GPX/CSV en Historial para sincronizarlo en edición.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        // GPS
        SectionCard(title = "GPS", icon = Icons.Rounded.GpsFixed) {
            Text("Frecuencia de posiciones", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(1_000L to "1 Hz", 500L to "2 Hz", 200L to "5 Hz", 2_000L to "0,5 Hz").forEach { (ms, n) ->
                    FilterChip(settings.gpsIntervalMs == ms, { update { it.copy(gpsIntervalMs = ms) } }, { Text(n) })
                }
            }
            Toggle("Ahorro de energía (GPS solo grabando)", settings.powerSave) { v -> update { it.copy(powerSave = v) } }
            Toggle("Registrar paquetes GPS en diagnóstico", settings.logGpsPackets) { v -> update { it.copy(logGpsPackets = v) } }
        }

        // Este teléfono + Wear OS
        SectionCard(title = "Capacidades del teléfono", icon = Icons.Rounded.PhoneAndroid) {
            KV("Bluetooth LE", if (!support.bleAvailable) "No disponible" else if (support.enabled) "Activado" else "Desactivado", if (support.enabled) SignalGreen else MaterialTheme.colorScheme.error)
            KV("Modo periférico (anunciar)", if (support.advertising) "Compatible" else "No disponible")
            KV("Anuncios múltiples", if (support.multipleAdvertising) "Sí" else "No")
            if (support.missingPermissions.isNotEmpty()) {
                Text(
                    "Faltan permisos: ${support.missingPermissions.joinToString { it.substringAfterLast('.') }}",
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                )
                Button(onClick = requestPermissions, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
                    Text("Conceder permisos")
                }
            }
        }

        SectionCard(title = "Reloj Wear OS", icon = Icons.Rounded.Watch) {
            Text(
                "Desde el reloj puedes conectar directamente por BLE (usando el GPS del propio reloj) o activar el modo Companion para que este teléfono mantenga el enlace y el GPS.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        // Matriz de compatibilidad X3 (desplegable para mantener la pantalla limpia)
        SectionCard(
            title = "Compatibilidad con Insta360 X3",
            icon = Icons.Rounded.CheckCircle,
            trailing = {
                Text(
                    text = if (showMatrix) "Ocultar" else "Ver detalle",
                    color = MaterialTheme.colorScheme.primary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clickable { showMatrix = !showMatrix },
                )
            },
        ) {
            if (!showMatrix) {
                Text(
                    "${X3FeatureMatrix.rows.size} funciones documentadas para Control Directo y GPS Remote.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                X3FeatureMatrix.rows.forEachIndexed { idx, r ->
                    if (idx > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Text(r.feature, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        StatusPill("BE80: ${shortVerif(r.direct)}", verifColor(r.direct), showDot = false)
                        StatusPill("CE80: ${shortVerif(r.remote)}", verifColor(r.remote), showDot = false)
                    }
                    if (r.note.isNotEmpty()) {
                        Text(r.note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }

        // Acerca de, InstaRemote Pro, Política de Privacidad y Guía de conexión
        SectionCard(
            title = stringResource(R.string.about_title),
            icon = Icons.Rounded.Info,
            trailing = {
                StatusPill(
                    text = if (proState.isPro) "PRO ✓" else "v1.0.0",
                    color = if (proState.isPro) SignalGreen else BrandBlue,
                    showDot = false,
                )
            },
        ) {
            if (!proState.isPro) {
                Button(
                    onClick = { onOpenPaywall(null) },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Text("Desbloquear InstaRemote Pro · ${proState.formattedPrice}", fontWeight = FontWeight.Bold)
                }
            }
            Text(
                stringResource(R.string.about_subtitle),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                stringResource(R.string.volume_shutter_hint),
                style = MaterialTheme.typography.bodySmall,
                color = PhotoCyan,
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilledTonalButton(
                    onClick = onShowOnboarding,
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Text(stringResource(R.string.about_replay_guide), fontSize = 12.sp)
                }
                OutlinedButton(
                    onClick = {
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://instaremote.app/privacy.html")))
                    },
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Text(stringResource(R.string.about_privacy), fontSize = 12.sp)
                }
                OutlinedButton(
                    onClick = {
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://instaremote.app")))
                    },
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Text(stringResource(R.string.about_website), fontSize = 12.sp)
                }
            }
        }
    }
}

private fun shortVerif(v: Verification) = when (v) {
    Verification.VERIFIED_X3 -> "X3 ✓"
    Verification.VERIFIED_OTHER -> "Otro modelo"
    Verification.INFERRED -> "Deducido"
    Verification.UNSUPPORTED -> "No"
}

private fun verifColor(v: Verification) = when (v) {
    Verification.VERIFIED_X3 -> SignalGreen
    Verification.VERIFIED_OTHER -> PhotoCyan
    Verification.INFERRED -> SimAmber
    Verification.UNSUPPORTED -> Color(0xFF71717A)
}

@Composable
fun Toggle(label: String, value: Boolean, onChange: (Boolean) -> Unit) = Row(
    modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f).padding(end = 12.dp))
    Switch(checked = value, onCheckedChange = onChange)
}

// ---------------------------------------------------------------- Diagnóstico

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DiagnosticsScreen(graph: AppGraph, modifier: Modifier, share: (String, String, String) -> Unit) {
    val entries by graph.diagnostics.entries.collectAsStateWithLifecycle()
    val m by graph.diagnostics.metrics.collectAsStateWithLifecycle()
    val st by graph.session.state.collectAsStateWithLifecycle()
    var filter by remember { mutableStateOf<LogKind?>(null) }
    var showHex by remember { mutableStateOf(true) }
    var console by remember { mutableStateOf("") }
    var consoleOut by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = 8.dp, bottom = 24.dp),
    ) {
        item {
            SimulationBanner(st)

            SectionCard(title = "Métricas BLE y GPS", icon = Icons.Rounded.BugReport) {
                KV("Estado", "${st.connection} · ${st.transport ?: "—"}")
                KV("MTU negociado", m.mtu?.toString() ?: "—")
                KV("Suscripciones", m.subscriptions.entries.joinToString { "${it.key}=${if (it.value) "sí" else "no"}" }.ifEmpty { "—" })
                KV("GPS enviados / fallidos", "${m.gpsSent} / ${m.gpsFailed}")
                KV("Frecuencia GPS", "%.2f Hz".format(Locale.US, m.gpsRateHz))
                KV("Errores", m.errors.toString(), if (m.errors > 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface)
                m.lastLatencyMs.forEach { (k, v) -> KV("Latencia $k", "$v ms") }
            }

            SectionCard(title = "Consola BLE (control directo)", icon = Icons.Rounded.Terminal) {
                Text(
                    "Formato: <código decimal> [cuerpo protobuf hex]. Ej.: \"15\" consulta el estado de captura.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = console,
                        onValueChange = { console = it },
                        modifier = Modifier.weight(1f),
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        placeholder = { Text("15", fontFamily = FontFamily.Monospace) },
                    )
                    FilledTonalIconButton(
                        enabled = console.isNotBlank(),
                        onClick = { scope.launch { consoleOut = graph.devConsole(console) } },
                        modifier = Modifier.size(48.dp),
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = "Enviar")
                    }
                }
                if (consoleOut.isNotEmpty()) {
                    Surface(
                        color = Color(0xFF0A0A0D),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            consoleOut,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 12.sp,
                            color = SignalGreen,
                            modifier = Modifier.padding(10.dp),
                        )
                    }
                }
            }

            // Filtros + Exportar / Limpiar
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text("Registro (${entries.size})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    IconButton(onClick = { share("diagnostico.txt", "text/plain", graph.diagnostics.export()) }) {
                        Icon(Icons.Rounded.Share, contentDescription = "Exportar registro")
                    }
                    IconButton(onClick = { graph.diagnostics.clear() }) {
                        Icon(Icons.Rounded.DeleteSweep, contentDescription = "Limpiar registro")
                    }
                }
            }
            FlowRow(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                FilterChip(filter == null, { filter = null }, { Text("Todo") })
                LogKind.entries.forEach { k -> FilterChip(filter == k, { filter = k }, { Text(k.name) }) }
                FilterChip(showHex, { showHex = !showHex }, { Text("Hex") })
            }
            Spacer(Modifier.height(6.dp))
        }

        val list = entries.asReversed().filter { filter == null || it.kind == filter }
        items(list.size) { i ->
            val e = list[i]
            val kindColor = when (e.kind) {
                LogKind.TX -> BrandBlue
                LogKind.RX -> SignalGreen
                LogKind.ERROR -> RecRed
                LogKind.EVENT -> SimAmber
                LogKind.GATT -> PhotoCyan
            }
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 3.dp),
            ) {
                Column(Modifier.padding(horizontal = 10.dp, vertical = 7.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            e.kind.name,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = kindColor,
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .background(kindColor.copy(alpha = 0.14f))
                                .padding(horizontal = 5.dp, vertical = 1.dp),
                        )
                        Text(
                            "${timeFmt.format(Instant.ofEpochMilli(e.utcMillis))} · ${e.channel}",
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Text(
                        e.message,
                        fontSize = 12.sp,
                        fontFamily = FontFamily.Monospace,
                        color = if (e.kind == LogKind.ERROR) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                    )
                    if (showHex && e.hex != null) {
                        Text(
                            e.hex!!,
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace,
                            color = MaterialTheme.colorScheme.outline,
                        )
                    }
                }
            }
        }
    }
}
