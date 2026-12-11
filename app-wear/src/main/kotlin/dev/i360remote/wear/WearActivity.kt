package dev.i360remote.wear

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.wear.ambient.AmbientLifecycleObserver
import androidx.wear.compose.foundation.lazy.TransformingLazyColumn
import androidx.wear.compose.foundation.lazy.rememberTransformingLazyColumnState
import androidx.wear.compose.material3.AppScaffold
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.ButtonDefaults
import androidx.wear.compose.material3.ListHeader
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.SwitchButton
import androidx.wear.compose.material3.Text
import androidx.wear.compose.navigation.SwipeDismissableNavHost
import androidx.wear.compose.navigation.composable
import androidx.wear.compose.navigation.rememberSwipeDismissableNavController
import dev.i360remote.bluetooth.ScannedCamera
import dev.i360remote.domain.CameraCommand
import dev.i360remote.domain.CameraTarget
import dev.i360remote.domain.ConnectionMode
import dev.i360remote.domain.ConnectionState
import dev.i360remote.domain.GpsQuality
import dev.i360remote.domain.TransportKind
import dev.i360remote.runtime.AppGraph
import dev.i360remote.runtime.CameraForegroundService
import dev.i360remote.storage.Settings
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale

class WearActivity : ComponentActivity() {
    private val graph by lazy { AppGraph.get(this, isWatch = true) }
    private val billing by lazy { WearProBilling(applicationContext) }
    private var ambient by mutableStateOf(false)
    private val launcher = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { }

    private val ambientObserver by lazy {
        AmbientLifecycleObserver(this, object : AmbientLifecycleObserver.AmbientLifecycleCallback {
            override fun onEnterAmbient(ambientDetails: AmbientLifecycleObserver.AmbientDetails) { ambient = true }
            override fun onExitAmbient() { ambient = false }
        })
    }

    override fun onDestroy() {
        billing.end()
        super.onDestroy()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        billing.start()
        lifecycle.addObserver(ambientObserver)
        if (graph.bleSupport().missingPermissions.isNotEmpty()) {
            launcher.launch(
                buildList {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        add(Manifest.permission.BLUETOOTH_SCAN)
                        add(Manifest.permission.BLUETOOTH_CONNECT)
                        add(Manifest.permission.BLUETOOTH_ADVERTISE)
                    }
                    add(Manifest.permission.ACCESS_FINE_LOCATION)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) add(Manifest.permission.POST_NOTIFICATIONS)
                }.toTypedArray(),
            )
        }
        handleTileCommand(intent)
        setContent { MaterialTheme { App() } }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleTileCommand(intent)
    }

    /** La Tile manda órdenes explícitas (start/stop/photo), nunca un toggle. */
    private fun handleTileCommand(i: Intent?) {
        val cmd = when (i?.getStringExtra(EXTRA_COMMAND)) {
            "start" -> CameraCommand.StartRecording
            "stop" -> CameraCommand.StopRecording
            "photo" -> CameraCommand.TakePhoto()
            "connect" -> { graph.settings.value.lastCamera?.let(graph::connect); null }
            else -> null
        } ?: return
        graph.scope.launch { graph.command(cmd) }
    }

    @Composable
    private fun App() {
        val nav = rememberSwipeDismissableNavController()
        val sessionState by graph.session.state.collectAsStateWithLifecycle()
        val settings by graph.settings.collectAsStateWithLifecycle()
        val pro by billing.state.collectAsStateWithLifecycle()
        var prevRec by remember { mutableStateOf(sessionState.isRecording) }
        var prevConn by remember { mutableStateOf(sessionState.canCommand) }

        LaunchedEffect(sessionState.isRecording, sessionState.canCommand, sessionState.connection) {
            if (settings.vibration) {
                if (sessionState.isRecording && !prevRec) {
                    WearHaptics.recStarted(this@WearActivity)
                } else if (!sessionState.isRecording && prevRec && sessionState.canCommand) {
                    WearHaptics.recStopped(this@WearActivity)
                } else if (prevConn && !sessionState.canCommand &&
                    (sessionState.connection == ConnectionState.DISCONNECTED || sessionState.connection == ConnectionState.ERROR)
                ) {
                    WearHaptics.disconnectAlert(this@WearActivity)
                }
            }
            prevRec = sessionState.isRecording
            prevConn = sessionState.canCommand
        }

        AppScaffold {
            SwipeDismissableNavHost(nav, startDestination = "main") {
                composable("main") {
                    WatchMainScreen(
                        graph = graph,
                        ambient = ambient,
                        isPro = pro.isPro,
                        onRequirePro = { billing.launchPurchase(this@WearActivity) },
                        onTelemetry = { nav.navigate("telemetry") },
                        onSettings = { nav.navigate("settings") },
                    )
                }
                composable("telemetry") { TelemetryScreen() }
                composable("settings") { SettingsScreen() }
            }
        }
    }

    @Composable
    private fun TelemetryScreen() {
        val st by graph.session.state.collectAsStateWithLifecycle()
        val gps by graph.gps.status.collectAsStateWithLifecycle()
        val stream by graph.streamer.stats.collectAsStateWithLifecycle()
        val phone by graph.sync.remoteState.collectAsStateWithLifecycle()
        val settings by graph.settings.collectAsStateWithLifecycle()
        val pro by billing.state.collectAsStateWithLifecycle()
        val scope = rememberCoroutineScope()
        val t = st.telemetry
        val listState = rememberTransformingLazyColumnState()

        ScreenScaffold(scrollState = listState) {
            TransformingLazyColumn(
                state = listState,
                contentPadding = PaddingValues(top = 28.dp, bottom = 36.dp, start = 12.dp, end = 12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxSize().background(Color.Black),
            ) {
                item { ListHeader { Text("Telemetría") } }
                item { TelemetryRow("Cámara", st.target?.name ?: settings.lastCamera?.name ?: "—") }
                item { TelemetryRow("Estado", CameraForegroundService.stateText(st)) }
                item { TelemetryRow("Modo", t.mode?.label ?: t.remoteDisplay ?: "—") }
                item { TelemetryRow("Batería", t.batteryPercent?.let { "$it%" } ?: "—") }
                item { TelemetryRow("Libre", t.storageFreeBytes?.let { "%.1f GB".format(Locale.US, it / 1e9) } ?: "—") }
                item { TelemetryRow("Señal BT", t.rssi?.let { "$it dBm" } ?: "—") }
                if (st.transport == TransportKind.COMPANION) {
                    item { TelemetryRow("GPS móvil", phone?.gpsQuality?.let(::gpsShort) ?: "—") }
                    item { TelemetryRow("Satélites", phone?.gpsSatellites?.toString() ?: "—") }
                } else {
                    item { TelemetryRow("GPS", gpsShort(gps.quality)) }
                    item { TelemetryRow("Satélites", "${gps.satellitesUsed ?: "—"}/${gps.satellitesVisible ?: "—"}") }
                    item { TelemetryRow("Precisión", gps.lastFix?.horizontalAccuracyM?.let { "±%.0f m".format(Locale.US, it) } ?: "—") }
                    item { TelemetryRow("Enviadas", "${stream.sent} (%.1f Hz)".format(Locale.US, stream.rateHz)) }
                }
                st.lastResult?.let { res ->
                    item { TelemetryRow("Último", res) }
                }
                if (st.connection == ConnectionState.DISCONNECTED || st.connection == ConnectionState.ERROR) {
                    val target = st.target ?: settings.lastCamera
                    val isCompanion = settings.connectionMode == ConnectionMode.COMPANION
                    if (target != null || isCompanion) {
                        item {
                            Button(
                                onClick = {
                                    if (!pro.isPro) {
                                        billing.launchPurchase(this@WearActivity)
                                    } else {
                                        scope.launch { graph.wake(target) }
                                    }
                                },
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    when {
                                        !pro.isPro -> "Encender · PRO"
                                        isCompanion -> "Encender (móvil)"
                                        else -> "Encender (BLE)"
                                    },
                                )
                            }
                        }
                    }
                }
                if (st.canCommand && !st.isRecording) {
                    item {
                        val timerOptions = listOf(0, 3, 5, 10)
                        val cur = t.selfTimerSeconds ?: 0
                        val next = timerOptions[(timerOptions.indexOf(cur) + 1) % timerOptions.size]
                        Button(
                            onClick = { scope.launch { graph.command(CameraCommand.SetSelfTimer(next)) } },
                            colors = ButtonDefaults.buttonColors(containerColor = SurfaceDark, contentColor = Color.White),
                            modifier = Modifier.fillMaxWidth(),
                        ) { Text("Temporizador: ${if (cur == 0) "Off" else "${cur}s"}") }
                    }
                    if (!(st.target?.model == "X3" && st.transport == TransportKind.DIRECT_BLE)) {
                        item {
                            Button(
                                onClick = { scope.launch { graph.command(CameraCommand.PowerOff) } },
                                colors = ButtonDefaults.buttonColors(containerColor = SurfaceMuted, contentColor = Color(0xFFFF8A80)),
                                modifier = Modifier.fillMaxWidth(),
                            ) { Text("Apagar cámara") }
                        }
                    }
                }
                if (st.connection != ConnectionState.DISCONNECTED) {
                    item {
                        Button(
                            onClick = { graph.disconnect() },
                            colors = ButtonDefaults.buttonColors(containerColor = SurfaceDark, contentColor = Color.White),
                            modifier = Modifier.fillMaxWidth(),
                        ) { Text("Desconectar") }
                    }
                }
            }
        }
    }

    @Composable
    private fun SettingsScreen() {
        val s by graph.settings.collectAsStateWithLifecycle()
        val pro by billing.state.collectAsStateWithLifecycle()
        val scope = rememberCoroutineScope()
        val found = remember { mutableStateListOf<ScannedCamera>() }
        var scanJob by remember { mutableStateOf<Job?>(null) }
        val support = remember { graph.bleSupport() }
        fun update(f: (Settings) -> Settings) = scope.launch { graph.settingsStore.update(f) }
        val listState = rememberTransformingLazyColumnState()

        ScreenScaffold(scrollState = listState) {
            TransformingLazyColumn(
                state = listState,
                contentPadding = PaddingValues(top = 28.dp, bottom = 36.dp, start = 10.dp, end = 10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxSize().background(Color.Black),
            ) {
                item { ListHeader { Text("Conexión") } }
                item {
                    Button(
                        onClick = {
                            if (!pro.isPro) billing.launchPurchase(this@WearActivity)
                            else billing.restore(silent = false)
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (pro.isPro) Color(0xFF143521) else Color(0xFF3A2D0B),
                            contentColor = if (pro.isPro) Color(0xFF34C759) else SimAmber,
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = pro.message ?: if (pro.isPro) "InstaRemote Pro ✓" else "Desbloquear Pro · ${pro.formattedPrice}",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                item {
                    Toggle("Companion (teléfono)", s.connectionMode == ConnectionMode.COMPANION) { on ->
                        update { it.copy(connectionMode = if (on) ConnectionMode.COMPANION else ConnectionMode.WATCH_DIRECT) }
                    }
                }
                if (s.connectionMode != ConnectionMode.COMPANION) {
                    item {
                        Toggle("Emular GPS Remote", s.transport == TransportKind.GPS_REMOTE, enabled = support.advertising) { on ->
                            update { it.copy(transport = if (on) TransportKind.GPS_REMOTE else TransportKind.DIRECT_BLE) }
                        }
                    }
                    item {
                        Toggle("Simulación", s.transport == TransportKind.SIMULATED) { on ->
                            update { it.copy(transport = if (on) TransportKind.SIMULATED else TransportKind.DIRECT_BLE) }
                        }
                    }
                }
                item { Toggle("Reconexión auto.", s.autoReconnect) { v -> update { it.copy(autoReconnect = v) } } }
                item { Toggle("Vibración", s.vibration) { v -> update { it.copy(vibration = v) } } }
                item { Toggle("Ahorro energía", s.powerSave) { v -> update { it.copy(powerSave = v) } } }
                item { Toggle("GPS a 2 Hz", s.gpsIntervalMs == 500L) { v -> update { it.copy(gpsIntervalMs = if (v) 500 else 1_000) } } }

                item { ListHeader { Text("Cámaras") } }
                s.knownCameras.forEach { c ->
                    item {
                        Button(
                            onClick = { graph.connect(c) },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (c == s.lastCamera) Color(0xFF1E3A5F) else SurfaceDark,
                                contentColor = Color.White,
                            ),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(c.name + if (c == s.lastCamera) " ✓" else "", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
                item {
                    Button(
                        onClick = {
                            if (scanJob != null) { scanJob?.cancel(); return@Button }
                            found.clear()
                            scanJob = scope.launch {
                                try { graph.scanner.scan().collect { c -> if (found.none { it.address == c.address }) found += c } }
                                catch (_: Exception) { } finally { scanJob = null }
                            }
                            scope.launch { delay(15_000); scanJob?.cancel() }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text(if (scanJob != null) "Buscando… (parar)" else "Buscar cámaras") }
                }
                found.forEach { c ->
                    item {
                        Button(
                            onClick = { scope.launch { graph.settingsStore.rememberCamera(CameraTarget(c.address, c.name)) } },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text("+ ${c.name}", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
                item { TelemetryRow("Periférico BLE", if (support.advertising) "sí" else "no") }
            }
        }
    }

    @Composable
    private fun Toggle(label: String, checked: Boolean, enabled: Boolean = true, onChange: (Boolean) -> Unit) =
        SwitchButton(
            checked = checked,
            onCheckedChange = onChange,
            enabled = enabled,
            modifier = Modifier.fillMaxWidth(),
            label = { Text(label, maxLines = 2, overflow = TextOverflow.Ellipsis) },
        )

    @Composable
    private fun TelemetryRow(k: String, v: String) = Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(SurfaceDark)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(k, fontSize = 11.sp, color = Color(0xFF9E9EA4))
        Text(
            v,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            color = Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = 8.dp),
        )
    }

    companion object {
        const val EXTRA_COMMAND = "command"
        fun hms(sec: Long?) = sec?.let { "%02d:%02d:%02d".format(it / 3600, it / 60 % 60, it % 60) } ?: ""
        fun gpsShort(q: GpsQuality) = when (q) {
            GpsQuality.NO_PERMISSION -> "sin permiso"
            GpsQuality.DISABLED -> "off"
            GpsQuality.SEARCHING -> "buscando"
            GpsQuality.POOR -> "débil"
            GpsQuality.GOOD -> "bueno"
            GpsQuality.EXCELLENT -> "óptimo"
            GpsQuality.STALE -> "perdido"
        }
        fun gpsColor(q: GpsQuality) = when (q) {
            GpsQuality.GOOD, GpsQuality.EXCELLENT -> Color(0xFF81C784)
            GpsQuality.POOR, GpsQuality.SEARCHING -> Color(0xFFFFD54F)
            else -> Color(0xFFFF8A80)
        }
    }
}
