package dev.i360remote.storage

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TrackExporterTest {
    private val s = SessionEntity(id = 1, cameraName = "X3 <7KCMTK>", transport = "DIRECT_BLE", startUtc = 0)
    private val pts = listOf(
        TrackPointEntity(1, 1, 1_767_268_800_000, 40.4168, -3.7038, 657.0, 5.5, 90.0, 3.2, 11),
        TrackPointEntity(2, 1, 1_767_268_801_000, 40.4169, -3.7037, null, null, null, null, null),
    )

    @Test fun gpxIsWellFormedAndEscaped() {
        val g = TrackExporter.gpx(s, pts)
        assertTrue(g.contains("X3 &lt;7KCMTK&gt;"))
        assertTrue(g.contains("""<trkpt lat="40.4168000" lon="-3.7038000"><ele>657.0</ele><time>2026-01-01T12:00:00Z</time><sat>11</sat></trkpt>"""))
        assertEquals(2, Regex("<trkpt ").findAll(g).count())
    }

    @Test fun csvHasHeaderAndEmptyOptionalFields() {
        val lines = TrackExporter.csv(pts).trim().lines()
        assertEquals(3, lines.size)
        assertEquals("2026-01-01T12:00:01Z,40.4169000,-3.7037000,,,,,", lines[2])
    }
}
