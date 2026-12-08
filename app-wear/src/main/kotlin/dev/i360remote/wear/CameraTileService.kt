package dev.i360remote.wear

import android.app.PendingIntent
import android.content.Intent
import android.os.SystemClock
import androidx.concurrent.futures.CallbackToFutureAdapter
import androidx.wear.protolayout.ActionBuilders
import androidx.wear.protolayout.ColorBuilders.argb
import androidx.wear.protolayout.DimensionBuilders.dp
import androidx.wear.protolayout.DimensionBuilders.sp
import androidx.wear.protolayout.LayoutElementBuilders
import androidx.wear.protolayout.ModifiersBuilders
import androidx.wear.protolayout.ResourceBuilders
import androidx.wear.protolayout.TimelineBuilders
import androidx.wear.tiles.RequestBuilders
import androidx.wear.tiles.TileBuilders
import androidx.wear.tiles.TileService
import com.google.common.util.concurrent.ListenableFuture
import androidx.wear.watchface.complications.data.ComplicationData
import androidx.wear.watchface.complications.data.ComplicationType
import androidx.wear.watchface.complications.data.PlainComplicationText
import androidx.wear.watchface.complications.data.RangedValueComplicationData
import androidx.wear.watchface.complications.data.ShortTextComplicationData
import androidx.wear.watchface.complications.datasource.ComplicationRequest
import androidx.wear.watchface.complications.datasource.SuspendingComplicationDataSourceService
import dev.i360remote.domain.CameraStatus
import dev.i360remote.runtime.AppGraph
import dev.i360remote.runtime.CameraForegroundService

/**
 * Tile: estado + botón grande. Envía órdenes explícitas (start/stop), calculadas a partir del estado
 * confirmado en el momento de dibujar; el controlador vuelve a comprobarlo antes de enviar.
 */
class CameraTileService : TileService() {
    private fun launch(command: String) = ActionBuilders.LaunchAction.Builder()
        .setAndroidActivity(
            ActionBuilders.AndroidActivity.Builder()
                .setPackageName(packageName)
                .setClassName(WearActivity::class.java.name)
                .addKeyToExtraMapping(WearActivity.EXTRA_COMMAND, ActionBuilders.AndroidStringExtra.Builder().setValue(command).build())
                .build(),
        ).build()

    private fun text(s: String, size: Float, color: Int) = LayoutElementBuilders.Text.Builder()
        .setText(s)
        .setFontStyle(LayoutElementBuilders.FontStyle.Builder().setSize(sp(size)).setColor(argb(color)).build())
        .build()

    private fun layout(st: CameraStatus): LayoutElementBuilders.LayoutElement {
        val (label, cmd, bg) = when {
            st.isRecording -> Triple("STOP", "stop", 0xFFFFFFFF.toInt())
            st.canCommand -> Triple("REC", "start", 0xFFE53935.toInt())
            else -> Triple("Conectar", "connect", 0xFF424242.toInt())
        }
        val button = LayoutElementBuilders.Box.Builder()
            .setWidth(dp(84f)).setHeight(dp(84f))
            .setModifiers(
                ModifiersBuilders.Modifiers.Builder()
                    .setBackground(ModifiersBuilders.Background.Builder().setColor(argb(bg)).setCorner(ModifiersBuilders.Corner.Builder().setRadius(dp(42f)).build()).build())
                    .setClickable(ModifiersBuilders.Clickable.Builder().setId(cmd).setOnClick(launch(cmd)).build())
                    .build(),
            )
            .addContent(text(label, 18f, if (st.isRecording) 0xFFE53935.toInt() else 0xFFFFFFFF.toInt()))
            .build()
        val secs = st.recordingSeconds(SystemClock.elapsedRealtime())
        val status = listOfNotNull(
            if (st.simulated) "SIMULACIÓN" else null,
            CameraForegroundService.stateText(st),
            st.telemetry.batteryPercent?.let { "$it%" },
        ).joinToString(" · ")
        return LayoutElementBuilders.Column.Builder()
            .setHorizontalAlignment(LayoutElementBuilders.HORIZONTAL_ALIGN_CENTER)
            .addContent(text(st.target?.name ?: "Insta360", 13f, 0xFFBDBDBD.toInt()))
            .addContent(text(status, 12f, 0xFFFFFFFF.toInt()))
            .addContent(LayoutElementBuilders.Spacer.Builder().setHeight(dp(6f)).build())
            .addContent(button)
            .addContent(text(secs?.let { WearActivity.hms(it) } ?: "", 14f, 0xFFE53935.toInt()))
            .build()
    }

    override fun onTileRequest(requestParams: RequestBuilders.TileRequest): ListenableFuture<TileBuilders.Tile> =
        CallbackToFutureAdapter.getFuture { c ->
            val st = AppGraph.existing().session.state.value
            c.set(
                TileBuilders.Tile.Builder()
                    .setResourcesVersion("1")
                    // Mientras graba, refresco periódico para el cronómetro; si no, solo bajo demanda.
                    .setFreshnessIntervalMillis(if (st.isRecording) 30_000 else 0)
                    .setTileTimeline(TimelineBuilders.Timeline.fromLayoutElement(layout(st)))
                    .build(),
            )
            "tile"
        }

    override fun onTileResourcesRequest(requestParams: RequestBuilders.ResourcesRequest): ListenableFuture<ResourceBuilders.Resources> =
        CallbackToFutureAdapter.getFuture { c -> c.set(ResourceBuilders.Resources.Builder().setVersion("1").build()); "res" }
}

/** Complicación: REC o batería de la cámara (rango) para la esfera. */
class CameraComplicationService : SuspendingComplicationDataSourceService() {
    private fun tap() = PendingIntent.getActivity(this, 0, Intent(this, WearActivity::class.java), PendingIntent.FLAG_IMMUTABLE)

    private fun data(type: ComplicationType, st: CameraStatus?): ComplicationData? {
        val label = when {
            st == null -> "360"
            st.isRecording -> "REC"
            st.canCommand -> st.telemetry.batteryPercent?.let { "$it%" } ?: "OK"
            else -> "—"
        }
        val desc = PlainComplicationText.Builder("Insta360: $label").build()
        return when (type) {
            ComplicationType.SHORT_TEXT -> ShortTextComplicationData.Builder(PlainComplicationText.Builder(label).build(), desc)
                .setTitle(PlainComplicationText.Builder("360").build()).setTapAction(tap()).build()
            ComplicationType.RANGED_VALUE -> RangedValueComplicationData.Builder((st?.telemetry?.batteryPercent ?: 0).toFloat(), 0f, 100f, desc)
                .setText(PlainComplicationText.Builder(label).build()).setTapAction(tap()).build()
            else -> null
        }
    }

    override fun getPreviewData(type: ComplicationType) = data(type, null)

    override suspend fun onComplicationRequest(request: ComplicationRequest): ComplicationData? =
        data(request.complicationType, AppGraph.existing().session.state.value)
}
