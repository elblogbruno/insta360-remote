package dev.i360remote.mobile

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import android.os.SystemClock
import dev.i360remote.domain.CameraCommand
import dev.i360remote.domain.CameraMode
import dev.i360remote.domain.CameraStatus
import dev.i360remote.domain.GpsQuality
import dev.i360remote.domain.Lens
import dev.i360remote.domain.X3Resolutions
import dev.i360remote.runtime.AppGraph
import dev.i360remote.runtime.CameraForegroundService
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale

val RecRed = Color(0xFFE53935)

@Composable
fun SimulationBanner(st: CameraStatus) {
    if (!st.simulated) return
    Text(
        "SIMULACIÓN — no hay cámara real",
        color = Color.Black, fontWeight = FontWeight.Bold,
        modifier = Modifier.fillMaxWidth().background(Color(0xFFFFC107)).padding(8.dp),
    )
}

@Composable
fun Section(title: String, content: @Composable () -> Unit) {
    Card(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp)) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
            content()
        }
    }
}

@Composable
fun KV(k: String, v: String) = Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
    Text(k, style = MaterialTheme.typography.bodyMedium)
    Text(v, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
}

fun hms(sec: Long?) = sec?.let { "%02d:%02d:%02d".format(it / 3600, it / 60 % 60, it % 60) } ?: "--:--:--"
fun gb(bytes: Long?) = bytes?.let { "%.1f GB".format(Locale.US, it / 1e9) } ?: "—"
fun gpsLabel(q: GpsQuality) = when (q) {
    GpsQuality.NO_PERMISSION -> "Sin permiso"
    GpsQuality.DISABLED -> "Apagado"
    GpsQuality.SEARCHING -> "Buscando"
    GpsQuality.POOR -> "Débil"
    GpsQuality.GOOD -> "Bueno"
    GpsQuality.EXCELLENT -> "Excelente"
    GpsQuality.STALE -> "Sin señal reciente"
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CameraScreen(graph: AppGraph, modifier: Modifier) {
    val st by graph.session.state.collectAsStateWithLifecycle()
    val gps by graph.gps.status.collectAsStateWithLifecycle()
    val stream by graph.streamer.stats.collectAsStateWithLifecycle()
    val settings by graph.settings.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var now by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    LaunchedEffect(Unit) { while (true) { now = SystemClock.elapsedRealtime(); delay(500) } }
    val t = st.telemetry
    val caps = graph.session.transport.value?.capabilities
    fun send(c: CameraCommand) = scope.launch { graph.command(c) }

    Column(modifier.verticalScroll(rememberScrollState())) {
        SimulationBanner(st)
        Section("Conexión") {
            KV("Cámara", st.target?.name ?: "—")
            KV("Estado", CameraForegroundService.stateText(st))
            KV("Transporte", st.transport?.name ?: "—")
            st.lastError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val target = st.target ?: settings.lastCamera
                if (st.connection == dev.i360remote.domain.ConnectionState.DISCONNECTED || st.connection == dev.i360remote.domain.ConnectionState.ERROR) {
                    Button(enabled = target != null, onClick = { target?.let(graph::connect) }) { Text("Conectar") }
                    OutlinedButton(enabled = target != null, onClick = { scope.launch { target?.let { graph.wake(it) } } }) { Text("Encender (BLE)") }
                } else {
                    OutlinedButton(onClick = { graph.disconnect() }) { Text("Desconectar") }
                }
            }
            if (target(st, settings.lastCamera) == null) Text("Añade una cámara en Dispositivos.")
        }

        // Grabación: el botón refleja el estado CONFIRMADO por la cámara.
        Column(Modifier.fillMaxWidth().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(hms(st.recordingSeconds(now)), fontSize = 40.sp, fontWeight = FontWeight.Bold, color = if (st.isRecording) RecRed else Color.Unspecified)
            Spacer(Modifier.height(8.dp))
            Button(
                enabled = st.canCommand && st.pendingCommand == null,
                onClick = { send(if (st.isRecording) CameraCommand.StopRecording else CameraCommand.StartRecording) },
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(containerColor = RecRed),
                modifier = Modifier.size(120.dp),
            ) { Text(if (st.isRecording) "STOP" else "REC", fontSize = 26.sp, fontWeight = FontWeight.Bold) }
            Spacer(Modifier.height(8.dp))
            OutlinedButton(enabled = st.canCommand && st.pendingCommand == null, onClick = { send(CameraCommand.TakePhoto()) }) { Text("Foto") }
            st.pendingCommand?.let { Text("Enviando: $it…") }
            st.lastResult?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
            if (t.recording == null && st.canCommand) Text("Estado de grabación desconocido", color = MaterialTheme.colorScheme.error)
        }

        Section("Cámara") {
            KV("Batería", t.batteryPercent?.let { "$it%" + if (t.charging == true) " (cargando)" else "" } ?: "—")
            KV("Almacenamiento", if (t.storageFreeBytes != null) "${gb(t.storageFreeBytes)} libres de ${gb(t.storageTotalBytes)}" else "—")
            KV("Modo", t.mode?.label ?: t.remoteDisplay ?: "—")
            KV("Lente", t.mode?.lens?.let { if (it == Lens.DUAL_360) "360°" else if (it == Lens.FRONT) "Frontal" else "Trasera" } ?: "—")
            KV("Resolución", X3Resolutions.label(t.videoResolution))
            KV("Señal BT", t.rssi?.let { "$it dBm" } ?: "—")
            t.firmware?.let { KV("Firmware", it) }
        }

        Section("GPS") {
            KV("Calidad", gpsLabel(gps.quality))
            KV("Satélites", "${gps.satellitesUsed ?: "—"} / ${gps.satellitesVisible ?: "—"}")
            gps.lastFix?.let { f ->
                KV("Posición", "%.6f, %.6f".format(Locale.US, f.latitude, f.longitude))
                KV("Precisión", f.horizontalAccuracyM?.let { "±%.0f m".format(Locale.US, it) } ?: "—")
            }
            KV("Envío a cámara", if (stream.active) "%.1f Hz · %d enviadas · %d fallidas".format(Locale.US, stream.rateHz, stream.sent, stream.failed) else "inactivo")
        }

        if (caps?.settings == true) Section("Ajustes de captura") {
            if (st.target?.model == "X3") Text(
                "En la X3 el modo lo aplica la app al grabar o disparar; la pantalla de la cámara puede no cambiar.",
                style = MaterialTheme.typography.bodySmall,
            )
            Text("Modo de vídeo")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(0, 3, 2, 1).forEach { m ->
                    FilterChip(t.mode?.videoSubMode == m, { send(CameraCommand.SetVideoSubMode(m)) }, { Text(CameraMode.VIDEO_NAMES[m]!!) }, enabled = st.canCommand && !st.isRecording)
                }
            }
            Text("Modo de foto")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(0, 1, 4).forEach { m ->
                    FilterChip(t.mode?.photoSubMode == m, { send(CameraCommand.SetPhotoSubMode(m)) }, { Text(CameraMode.PHOTO_NAMES[m]!!) }, enabled = st.canCommand && !st.isRecording)
                }
            }
            if (st.target?.model in setOf("X4", "X5")) Text("Lente")
            if (st.target?.model in setOf("X4", "X5")) FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(Lens.DUAL_360 to "360°", Lens.FRONT to "Frontal", Lens.REAR to "Trasera").forEach { (l, n) ->
                    FilterChip(t.mode?.lens == l, { send(CameraCommand.SetLens(l)) }, { Text(n) }, enabled = st.canCommand && !st.isRecording)
                }
            }
            Text("Resolución (vídeo 360)")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                X3Resolutions.VIDEO.forEach { (v, n) ->
                    FilterChip(t.videoResolution == v, { send(CameraCommand.SetVideoResolution(v)) }, { Text(n) }, enabled = st.canCommand && !st.isRecording)
                }
            }
            Text("Temporizador")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(0, 3, 5, 10).forEach { s ->
                    FilterChip(false, { send(CameraCommand.SetSelfTimer(s)) }, { Text(if (s == 0) "No" else "$s s") }, enabled = st.canCommand && !st.isRecording)
                }
            }
        }
        if (caps != null && !caps.settings) Section("Mando") {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(enabled = st.canCommand, onClick = { send(CameraCommand.CycleMode) }) { Text("Cambiar modo") }
            }
        }
        if (caps?.powerOff == true) Section("Energía") {
            OutlinedButton(enabled = st.canCommand && !st.isRecording, onClick = { send(CameraCommand.PowerOff) }) { Text("Apagar cámara") }
            OutlinedButton(enabled = st.canCommand, onClick = { send(CameraCommand.RefreshStatus) }) { Text("Actualizar estado") }
        }
        Spacer(Modifier.height(24.dp))
    }
}

private fun target(st: CameraStatus, last: dev.i360remote.domain.CameraTarget?) = st.target ?: last
