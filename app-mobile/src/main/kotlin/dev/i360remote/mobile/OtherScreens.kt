package dev.i360remote.mobile

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.i360remote.bluetooth.ScannedCamera
import dev.i360remote.domain.CameraTarget
import dev.i360remote.domain.ConnectionMode
import dev.i360remote.domain.LogKind
import dev.i360remote.domain.TransportKind
import dev.i360remote.domain.X3FeatureMatrix
import dev.i360remote.runtime.AppGraph
import dev.i360remote.storage.TrackExporter
import kotlinx.coroutines.Job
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
    Column(modifier.verticalScroll(rememberScrollState())) {
        SimulationBanner(st)
        Section(if (a.sessionId != null) "Sesión en curso #${a.sessionId}" else "Sin sesión activa") {
            KV("Duración", hms(a.durationMs / 1000))
            KV("Distancia", "%.2f km".format(Locale.US, a.distanceM / 1000))
            KV("Velocidad", a.speedMps?.let { "%.1f km/h".format(Locale.US, it * 3.6) } ?: "—")
            KV("Velocidad máx.", "%.1f km/h".format(Locale.US, a.maxSpeedMps * 3.6))
            KV("Altitud", a.altitudeM?.let { "%.0f m".format(Locale.US, it) } ?: "—")
            KV("Puntos", a.points.toString())
            Text("La sesión empieza y acaba cuando la cámara confirma que graba o para.", style = MaterialTheme.typography.bodySmall)
        }
        Section("Última posición") {
            val f = gps.lastFix
            if (f == null) Text("Sin posición") else {
                KV("Hora UTC", Instant.ofEpochMilli(f.utcMillis).toString())
                KV("Lat / Lon", "%.6f / %.6f".format(Locale.US, f.latitude, f.longitude))
                KV("Altitud", f.altitudeM?.let { "%.1f m".format(Locale.US, it) } ?: "—")
                KV("Rumbo", f.bearingDeg?.let { "%.0f°".format(Locale.US, it) } ?: "—")
                KV("Precisión", f.horizontalAccuracyM?.let { "±%.1f m".format(Locale.US, it) } ?: "—")
                KV("Satélites", f.satellites?.toString() ?: "—")
            }
        }
    }
}

// ---------------------------------------------------------------- Historial

@Composable
fun HistoryScreen(graph: AppGraph, modifier: Modifier, share: (String, String, String) -> Unit) {
    val dao = graph.database.dao()
    val sessions by dao.sessions().collectAsState(initial = emptyList())
    val scope = rememberCoroutineScope()
    LazyColumn(modifier.fillMaxSize()) {
        if (sessions.isEmpty()) item { Text("Aún no hay sesiones grabadas.", Modifier.padding(16.dp)) }
        items(sessions, key = { it.id }) { s ->
            Section("${dateFmt.format(Instant.ofEpochMilli(s.startUtc))} · ${s.cameraName ?: "—"}") {
                KV("Duración", hms(s.endUtc?.let { (it - s.startUtc) / 1000 }))
                KV("Distancia", "%.2f km".format(Locale.US, s.distanceM / 1000))
                KV("Puntos GPS", s.points.toString())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val base = "sesion_${s.id}"
                    TextButton(onClick = { scope.launch { share("$base.gpx", "application/gpx+xml", TrackExporter.gpx(s, dao.points(s.id))) } }) { Text("GPX") }
                    TextButton(onClick = { scope.launch { share("$base.csv", "text/csv", TrackExporter.csv(dao.points(s.id))) } }) { Text("CSV") }
                    TextButton(onClick = { scope.launch { dao.delete(s.id) } }) { Text("Borrar") }
                }
            }
        }
    }
}

// ---------------------------------------------------------------- Dispositivos y ajustes

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DevicesScreen(graph: AppGraph, modifier: Modifier, requestPermissions: () -> Unit) {
    val settings by graph.settings.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val found = remember { mutableStateListOf<ScannedCamera>() }
    var scanJob by remember { mutableStateOf<Job?>(null) }
    var scanError by remember { mutableStateOf<String?>(null) }
    val support = remember(settings) { graph.bleSupport() }
    fun update(f: (dev.i360remote.storage.Settings) -> dev.i360remote.storage.Settings) = scope.launch { graph.settingsStore.update(f) }

    Column(modifier.verticalScroll(rememberScrollState())) {
        Section("Este teléfono") {
            KV("Bluetooth LE", if (!support.bleAvailable) "No disponible" else if (support.enabled) "Activado" else "Desactivado")
            KV("Modo periférico (anunciar)", if (support.advertising) "Sí" else "No")
            KV("Anuncios múltiples", if (support.multipleAdvertising) "Sí" else "No")
            if (support.missingPermissions.isNotEmpty()) {
                Text("Faltan permisos: ${support.missingPermissions.joinToString { it.substringAfterLast('.') }}", color = MaterialTheme.colorScheme.error)
                Button(onClick = requestPermissions) { Text("Conceder permisos") }
            }
        }

        Section("Buscar cámaras") {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (scanJob == null) Button(onClick = {
                    found.clear(); scanError = null
                    scanJob = scope.launch {
                        try {
                            graph.scanner.scan().collect { c -> if (found.none { it.address == c.address }) found += c }
                        } catch (e: Exception) { scanError = e.message } finally { scanJob = null }
                    }
                    scope.launch { kotlinx.coroutines.delay(15_000); scanJob?.cancel() }
                }) { Text("Buscar") } else OutlinedButton(onClick = { scanJob?.cancel() }) { Text("Detener") }
            }
            scanError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            found.forEach { c ->
                Row(Modifier.fillMaxWidth().clickable { scope.launch { graph.settingsStore.rememberCamera(CameraTarget(c.address, c.name)) } }.padding(vertical = 6.dp)) {
                    Text("${c.name}  ${c.rssi} dBm", Modifier.weight(1f))
                    Text("Añadir", color = MaterialTheme.colorScheme.primary)
                }
            }
            Text("Enciende la cámara y activa su Bluetooth. Las cámaras se reconocen por nombre (\"X3 XXXXXX\") o por el servicio BE80.", style = MaterialTheme.typography.bodySmall)
        }

        Section("Cámaras conocidas") {
            if (settings.knownCameras.isEmpty()) Text("Ninguna")
            settings.knownCameras.forEach { c ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(c.name + if (c == settings.lastCamera) " (última)" else "", Modifier.weight(1f))
                    TextButton(onClick = { graph.connect(c) }) { Text("Conectar") }
                    TextButton(onClick = { scope.launch { graph.settingsStore.forgetCamera(c) } }) { Text("Olvidar") }
                }
            }
        }

        Section("Conexión") {
            Text("Método de control")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(settings.transport == TransportKind.DIRECT_BLE, { update { it.copy(transport = TransportKind.DIRECT_BLE) } }, { Text("Control directo (BE80)") })
                FilterChip(settings.transport == TransportKind.GPS_REMOTE, { update { it.copy(transport = TransportKind.GPS_REMOTE) } }, { Text("Emular GPS Remote") }, enabled = support.advertising)
                FilterChip(settings.transport == TransportKind.SIMULATED, { update { it.copy(transport = TransportKind.SIMULATED) } }, { Text("Simulación") })
            }
            if (settings.transport == TransportKind.SIMULATED) Text("Modo simulación: no se comunica con ninguna cámara real.", color = MaterialTheme.colorScheme.error)
            Toggle("Reconexión automática", settings.autoReconnect) { v -> update { it.copy(autoReconnect = v) } }
            Toggle("Sincronizar hora de la cámara", settings.syncCameraTime) { v -> update { it.copy(syncCameraTime = v) } }
            Toggle("Solicitar autorización (notificaciones push)", settings.requestAuthorization) { v -> update { it.copy(requestAuthorization = v) } }
        }

        Section("GPS") {
            Text("Frecuencia de posiciones")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(1_000L to "1 Hz", 500L to "2 Hz", 200L to "5 Hz", 2_000L to "0,5 Hz").forEach { (ms, n) ->
                    FilterChip(settings.gpsIntervalMs == ms, { update { it.copy(gpsIntervalMs = ms) } }, { Text(n) })
                }
            }
            Toggle("Ahorro de energía (GPS solo grabando)", settings.powerSave) { v -> update { it.copy(powerSave = v) } }
            Toggle("Registrar paquetes GPS en diagnóstico", settings.logGpsPackets) { v -> update { it.copy(logGpsPackets = v) } }
        }

        Section("Compatibilidad con la X3") {
            X3FeatureMatrix.rows.forEach { r ->
                Text(r.feature, style = MaterialTheme.typography.bodyMedium)
                Text("Directo: ${r.direct.label} · Mando: ${r.remote.label}", style = MaterialTheme.typography.bodySmall)
                if (r.note.isNotEmpty()) Text(r.note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline)
                HorizontalDivider()
            }
        }
        Section("Modo del reloj") {
            Text("En el reloj se elige: control directo desde el reloj, o Companion (este teléfono mantiene la conexión y el reloj manda las órdenes).", style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
fun Toggle(label: String, value: Boolean, onChange: (Boolean) -> Unit) = Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
    Text(label, Modifier.weight(1f))
    Switch(value, onChange)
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

    LazyColumn(modifier.fillMaxSize(), reverseLayout = false) {
        item {
            SimulationBanner(st)
            Section("Métricas") {
                KV("Estado", "${st.connection} · ${st.transport ?: "—"}")
                KV("MTU", m.mtu?.toString() ?: "—")
                KV("Suscripciones", m.subscriptions.entries.joinToString { "${it.key}=${if (it.value) "sí" else "no"}" }.ifEmpty { "—" })
                KV("GPS enviados / fallidos", "${m.gpsSent} / ${m.gpsFailed}")
                KV("Frecuencia GPS", "%.2f Hz".format(Locale.US, m.gpsRateHz))
                KV("Errores", m.errors.toString())
                m.lastLatencyMs.forEach { (k, v) -> KV("Latencia $k", "$v ms") }
            }
            Section("Consola de desarrollo (control directo)") {
                Text("Formato: <código decimal> [cuerpo protobuf en hex]. Ej.: \"15\" consulta el estado de captura.", style = MaterialTheme.typography.bodySmall)
                OutlinedTextField(console, { console = it }, Modifier.fillMaxWidth(), singleLine = true, label = { Text("Mensaje") })
                Button(enabled = console.isNotBlank(), onClick = { scope.launch { consoleOut = graph.devConsole(console) } }) { Text("Enviar") }
                if (consoleOut.isNotEmpty()) Text(consoleOut, fontFamily = FontFamily.Monospace, fontSize = 12.sp)
            }
            FlowRow(Modifier.padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(filter == null, { filter = null }, { Text("Todo") })
                LogKind.entries.forEach { k -> FilterChip(filter == k, { filter = k }, { Text(k.name) }) }
                FilterChip(showHex, { showHex = !showHex }, { Text("Hex") })
                TextButton(onClick = { share("diagnostico.txt", "text/plain", graph.diagnostics.export()) }) { Text("Exportar") }
                TextButton(onClick = { graph.diagnostics.clear() }) { Text("Limpiar") }
            }
        }
        val list = entries.asReversed().filter { filter == null || it.kind == filter }
        items(list.size) { i ->
            val e = list[i]
            Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 3.dp)) {
                Text(
                    "${timeFmt.format(Instant.ofEpochMilli(e.utcMillis))} ${e.kind} [${e.channel}] ${e.message}",
                    fontSize = 12.sp, fontFamily = FontFamily.Monospace,
                    color = if (e.kind == LogKind.ERROR) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                )
                if (showHex && e.hex != null) Text(e.hex!!, fontSize = 11.sp, fontFamily = FontFamily.Monospace, color = MaterialTheme.colorScheme.outline)
            }
        }
    }
}
