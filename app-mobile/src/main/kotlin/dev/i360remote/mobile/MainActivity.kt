package dev.i360remote.mobile

import android.Manifest
import android.app.Application
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.Route
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import dev.i360remote.domain.CameraCommand
import dev.i360remote.domain.ConnectionState
import dev.i360remote.runtime.AppGraph
import kotlinx.coroutines.launch
import java.io.File

class MobileApp : Application() {
    override fun onCreate() {
        super.onCreate()
        AppGraph.get(this, isWatch = false)
    }
}

private enum class Tab(@StringRes val titleRes: Int, val icon: ImageVector) {
    CAMERA(R.string.tab_camera, Icons.Rounded.PhotoCamera),
    ACTIVITY(R.string.tab_activity, Icons.Rounded.Route),
    HISTORY(R.string.tab_history, Icons.Rounded.History),
    DEVICES(R.string.tab_devices, Icons.Rounded.Devices),
    DIAGNOSTICS(R.string.tab_logs, Icons.Rounded.BugReport),
}

class MainActivity : ComponentActivity() {
    private val graph by lazy { AppGraph.get(this) }
    private val billing by lazy { ProBillingManager(applicationContext) }
    private val permissions = ActivityResultContracts.RequestMultiplePermissions()
    private val launcher = registerForActivityResult(permissions) { }
    private val audioPermLauncher = registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    fun requestAudioPermission() {
        audioPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
    }

    /** Permisos en primer plano; nunca ACCESS_BACKGROUND_LOCATION. */
    fun requestPermissions() {
        val list = buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                add(Manifest.permission.BLUETOOTH_SCAN)
                add(Manifest.permission.BLUETOOTH_CONNECT)
                add(Manifest.permission.BLUETOOTH_ADVERTISE)
            }
            add(Manifest.permission.ACCESS_FINE_LOCATION)
            add(Manifest.permission.ACCESS_COARSE_LOCATION)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) add(Manifest.permission.POST_NOTIFICATIONS)
        }
        launcher.launch(list.toTypedArray())
    }

    /** Comparte un texto como fichero (GPX, CSV, registro). */
    fun share(name: String, mime: String, content: String) {
        val dir = File(cacheDir, "exports").apply { mkdirs() }
        val f = File(dir, name).apply { writeText(content) }
        shareFile(f, mime)
    }

    /** Comparte un fichero existente (audio .m4a, GPX, CSV). */
    fun shareFile(file: File, mime: String) {
        val uri = FileProvider.getUriForFile(this, "$packageName.files", file)
        startActivity(
            Intent.createChooser(
                Intent(Intent.ACTION_SEND).setType(mime).putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION),
                file.name,
            ),
        )
    }

    /** Physical Volume Up / Down shutter trigger for glove & rain operation when connected. */
    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (keyCode == KeyEvent.KEYCODE_VOLUME_UP || keyCode == KeyEvent.KEYCODE_VOLUME_DOWN) {
            val st = graph.session.state.value
            if (st.canCommand && st.pendingCommand == null) {
                val isPhoto = st.telemetry.mode?.isPhoto == true && !st.isRecording
                val cmd = when {
                    st.isRecording -> CameraCommand.StopRecording
                    isPhoto -> CameraCommand.TakePhoto()
                    else -> CameraCommand.StartRecording
                }
                lifecycleScope.launch { graph.command(cmd) }
                return true
            }
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onDestroy() {
        billing.end()
        super.onDestroy()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        billing.start()
        val prefs = getSharedPreferences("instaremote_prefs", MODE_PRIVATE)
        val onboardingDone = prefs.getBoolean("onboarding_done", false)
        if (onboardingDone && graph.bleSupport().missingPermissions.isNotEmpty()) {
            requestPermissions()
        }
        setContent {
            Insta360MobileTheme {
                val proState by billing.state.collectAsStateWithLifecycle()
                var paywallFeature by rememberSaveable { mutableStateOf<String?>(null) }
                var showPaywall by rememberSaveable { mutableStateOf(false) }

                if (showPaywall && !proState.isPro) {
                    ProPaywallDialog(
                        billingState = proState,
                        highlightedFeature = paywallFeature,
                        onBuy = { billing.launchPurchase(this@MainActivity) },
                        onRestore = { billing.restorePurchases(silent = false) },
                        onDismiss = { showPaywall = false },
                    )
                }

                // Differentiated haptic alerts on confirmed REC start, stop, or unexpected disconnect
                val sessionState by graph.session.state.collectAsStateWithLifecycle()
                var prevRecording by remember { mutableStateOf(sessionState.isRecording) }
                var prevConnected by remember { mutableStateOf(sessionState.canCommand) }
                LaunchedEffect(sessionState.isRecording, sessionState.canCommand, sessionState.connection) {
                    if (sessionState.isRecording && !prevRecording) {
                        HapticPatterns.recStarted(this@MainActivity)
                    } else if (!sessionState.isRecording && prevRecording && sessionState.canCommand) {
                        HapticPatterns.recStopped(this@MainActivity)
                    } else if (prevConnected && !sessionState.canCommand &&
                        (sessionState.connection == ConnectionState.DISCONNECTED || sessionState.connection == ConnectionState.ERROR)
                    ) {
                        HapticPatterns.disconnectAlert(this@MainActivity)
                    }
                    prevRecording = sessionState.isRecording
                    prevConnected = sessionState.canCommand
                }

                var showOnboarding by rememberSaveable { mutableStateOf(!onboardingDone) }
                var startTab by rememberSaveable { mutableStateOf(Tab.CAMERA) }
                if (showOnboarding) {
                    OnboardingScreen(
                        onRequestPermissions = ::requestPermissions,
                        onFinishToDevices = {
                            prefs.edit().putBoolean("onboarding_done", true).apply()
                            startTab = Tab.DEVICES
                            showOnboarding = false
                        },
                        onFinishToCamera = {
                            prefs.edit().putBoolean("onboarding_done", true).apply()
                            startTab = Tab.CAMERA
                            showOnboarding = false
                        },
                    )
                } else {
                    Root(
                        initialTab = startTab,
                        proState = proState,
                        onOpenPaywall = { feature ->
                            paywallFeature = feature
                            showPaywall = true
                        },
                        onShowOnboarding = { showOnboarding = true },
                    )
                }
            }
        }
    }

    @Composable
    private fun Root(
        initialTab: Tab = Tab.CAMERA,
        proState: ProBillingState = ProBillingState(),
        onOpenPaywall: (String?) -> Unit = {},
        onShowOnboarding: () -> Unit = {},
    ) {
        var tab by rememberSaveable { mutableStateOf(initialTab) }
        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            bottomBar = {
                Column {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface,
                        tonalElevation = 0.dp,
                    ) {
                        Tab.entries.forEach { t ->
                            val label = stringResource(t.titleRes)
                            NavigationBarItem(
                                selected = tab == t,
                                onClick = { tab = t },
                                icon = { Icon(t.icon, contentDescription = label) },
                                label = { Text(label, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = MaterialTheme.colorScheme.primary,
                                    selectedTextColor = MaterialTheme.colorScheme.primary,
                                    indicatorColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                                ),
                            )
                        }
                    }
                }
            },
        ) { pad ->
            val m = Modifier.padding(pad).background(MaterialTheme.colorScheme.background)
            when (tab) {
                Tab.CAMERA -> CameraScreen(
                    graph,
                    m,
                    onGoToDevices = { tab = Tab.DEVICES },
                    onRequestAudioPermission = ::requestAudioPermission,
                    isPro = proState.isPro,
                    onRequirePro = onOpenPaywall,
                )
                Tab.ACTIVITY -> ActivityScreen(graph, m)
                Tab.HISTORY -> HistoryScreen(
                    graph,
                    m,
                    ::share,
                    ::shareFile,
                    isPro = proState.isPro,
                    onRequirePro = onOpenPaywall,
                )
                Tab.DEVICES -> DevicesScreen(
                    graph,
                    m,
                    ::requestPermissions,
                    ::requestAudioPermission,
                    onShowOnboarding = onShowOnboarding,
                    proState = proState,
                    onOpenPaywall = onOpenPaywall,
                )
                Tab.DIAGNOSTICS -> DiagnosticsScreen(graph, m, ::share)
            }
        }
    }
}
