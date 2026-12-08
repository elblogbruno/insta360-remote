package dev.i360remote.mobile

import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import dev.i360remote.domain.CameraCommand
import dev.i360remote.runtime.AppGraph
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Android Quick Settings Tile:
 * - Shows live Insta360 status (REC / Ready / Tap to open).
 * - Single tap toggles recording when connected, or opens InstaRemote when disconnected.
 */
class InstaRemoteTileService : TileService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    override fun onStartListening() {
        super.onStartListening()
        syncTile()
    }

    override fun onClick() {
        super.onClick()
        val graph = AppGraph.get(applicationContext, isWatch = false)
        val st = graph.session.state.value
        if (st.canCommand && st.pendingCommand == null) {
            scope.launch {
                val cmd = if (st.isRecording) CameraCommand.StopRecording else CameraCommand.StartRecording
                graph.command(cmd)
                syncTile()
            }
        } else {
            val intent = Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                val pi = PendingIntent.getActivity(
                    this,
                    0,
                    intent,
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                )
                startActivityAndCollapse(pi)
            } else {
                @Suppress("DEPRECATION")
                startActivityAndCollapse(intent)
            }
        }
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private fun syncTile() {
        val tile = qsTile ?: return
        val st = AppGraph.get(applicationContext, isWatch = false).session.state.value
        when {
            st.isRecording -> {
                tile.state = Tile.STATE_ACTIVE
                tile.label = getString(R.string.qs_tile_recording)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    tile.subtitle = st.target?.name ?: "Insta360"
                }
            }
            st.canCommand -> {
                tile.state = Tile.STATE_INACTIVE
                tile.label = getString(R.string.qs_tile_ready)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    tile.subtitle = st.target?.name ?: "Insta360"
                }
            }
            else -> {
                tile.state = Tile.STATE_INACTIVE
                tile.label = getString(R.string.app_name)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    tile.subtitle = getString(R.string.qs_tile_open)
                }
            }
        }
        tile.updateTile()
    }
}
