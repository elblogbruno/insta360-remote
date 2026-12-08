package dev.i360remote.mobile

import android.Manifest
import android.app.Application
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.Route
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.core.content.FileProvider
import dev.i360remote.runtime.AppGraph
import java.io.File

class MobileApp : Application() {
    override fun onCreate() {
        super.onCreate()
        AppGraph.get(this, isWatch = false)
    }
}

private enum class Tab(val title: String, val icon: ImageVector) {
    CAMERA("Cámara", Icons.Filled.PhotoCamera),
    ACTIVITY("Actividad", Icons.Filled.Route),
    HISTORY("Historial", Icons.Filled.History),
    DEVICES("Dispositivos", Icons.Filled.Devices),
    DIAGNOSTICS("Diagnóstico", Icons.Filled.BugReport),
}

class MainActivity : ComponentActivity() {
    private val graph by lazy { AppGraph.get(this) }
    private val permissions = ActivityResultContracts.RequestMultiplePermissions()
    private val launcher = registerForActivityResult(permissions) { }

    /** Permisos en primer plano; nunca ACCESS_BACKGROUND_LOCATION. */
    fun requestPermissions() {
        val list = buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                add(Manifest.permission.BLUETOOTH_SCAN); add(Manifest.permission.BLUETOOTH_CONNECT); add(Manifest.permission.BLUETOOTH_ADVERTISE)
            }
            add(Manifest.permission.ACCESS_FINE_LOCATION); add(Manifest.permission.ACCESS_COARSE_LOCATION)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) add(Manifest.permission.POST_NOTIFICATIONS)
        }
        launcher.launch(list.toTypedArray())
    }

    /** Comparte un texto como fichero (GPX, CSV, registro). */
    fun share(name: String, mime: String, content: String) {
        val dir = File(cacheDir, "exports").apply { mkdirs() }
        val f = File(dir, name).apply { writeText(content) }
        val uri = FileProvider.getUriForFile(this, "$packageName.files", f)
        startActivity(
            Intent.createChooser(
                Intent(Intent.ACTION_SEND).setType(mime).putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION),
                name,
            ),
        )
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (graph.bleSupport().missingPermissions.isNotEmpty()) requestPermissions()
        setContent { MaterialTheme(colorScheme = if (isSystemInDarkTheme()) darkColorScheme() else lightColorScheme()) { Root() } }
    }

    @Composable
    private fun Root() {
        var tab by rememberSaveable { mutableStateOf(Tab.CAMERA) }
        Scaffold(
            bottomBar = {
                NavigationBar {
                    Tab.entries.forEach { t ->
                        NavigationBarItem(selected = tab == t, onClick = { tab = t }, icon = { Icon(t.icon, null) }, label = { Text(t.title) })
                    }
                }
            },
        ) { pad ->
            val m = Modifier.padding(pad)
            when (tab) {
                Tab.CAMERA -> CameraScreen(graph, m)
                Tab.ACTIVITY -> ActivityScreen(graph, m)
                Tab.HISTORY -> HistoryScreen(graph, m, ::share)
                Tab.DEVICES -> DevicesScreen(graph, m, ::requestPermissions)
                Tab.DIAGNOSTICS -> DiagnosticsScreen(graph, m, ::share)
            }
        }
    }
}
