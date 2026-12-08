package dev.i360remote.storage

import java.time.Instant
import java.util.Locale

/** Exportación del recorrido local. Complementa (no sustituye) el GPS incrustado en el INSV. */
object TrackExporter {
    private fun esc(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")

    fun gpx(session: SessionEntity, points: List<TrackPointEntity>): String = buildString {
        appendLine("""<?xml version="1.0" encoding="UTF-8"?>""")
        appendLine("""<gpx version="1.1" creator="Insta360 Remote" xmlns="http://www.topografix.com/GPX/1/1">""")
        val name = esc("${session.cameraName ?: "Sesión"} ${Instant.ofEpochMilli(session.startUtc)}")
        appendLine("  <trk><name>$name</name><trkseg>")
        for (p in points) {
            append("""    <trkpt lat="${"%.7f".format(Locale.US, p.lat)}" lon="${"%.7f".format(Locale.US, p.lon)}">""")
            p.altitude?.let { append("<ele>${"%.1f".format(Locale.US, it)}</ele>") }
            append("<time>${Instant.ofEpochMilli(p.utc)}</time>")
            p.satellites?.let { append("<sat>$it</sat>") }
            appendLine("</trkpt>")
        }
        appendLine("  </trkseg></trk>")
        appendLine("</gpx>")
    }

    fun csv(points: List<TrackPointEntity>): String = buildString {
        appendLine("utc_iso,lat,lon,altitude_m,speed_mps,bearing_deg,accuracy_m,satellites")
        for (p in points) {
            appendLine(
                listOf(
                    Instant.ofEpochMilli(p.utc).toString(), "%.7f".format(Locale.US, p.lat), "%.7f".format(Locale.US, p.lon),
                    p.altitude?.let { "%.1f".format(Locale.US, it) }, p.speed?.let { "%.2f".format(Locale.US, it) },
                    p.bearing?.let { "%.1f".format(Locale.US, it) }, p.accuracy?.let { "%.1f".format(Locale.US, it) }, p.satellites,
                ).joinToString(",") { it?.toString() ?: "" },
            )
        }
    }
}
