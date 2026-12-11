package dev.i360remote.sync

import dev.i360remote.domain.CameraCommand
import dev.i360remote.domain.CameraMode
import dev.i360remote.domain.CameraStatus
import dev.i360remote.domain.CameraTarget
import dev.i360remote.domain.CameraTelemetry
import dev.i360remote.domain.CommandResult
import dev.i360remote.domain.ConnectionState
import dev.i360remote.domain.GpsQuality
import dev.i360remote.domain.Lens
import dev.i360remote.domain.TransportKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SyncCodecTest {
    @Test fun stateRoundTrip() {
        val st = CameraStatus(
            connection = ConnectionState.RECORDING, transport = TransportKind.DIRECT_BLE, target = CameraTarget("A", "X3 7KCMTK"),
            telemetry = CameraTelemetry(recording = true, batteryPercent = 64, mode = CameraMode(100, 0, Lens.DUAL_360), videoResolution = 10),
            lastResult = "Grabar: OK\nsalto",
        )
        val d = SyncCodec.decodeState(SyncCodec.encodeState(st, 42, GpsQuality.GOOD, 9, 1_000))
        assertEquals(ConnectionState.RECORDING, d.connection)
        assertEquals("X3 7KCMTK", d.cameraName)
        assertEquals(true, d.telemetry.recording)
        assertEquals(64, d.telemetry.batteryPercent)
        assertEquals(Lens.DUAL_360, d.telemetry.mode?.lens)
        assertEquals(42L, d.recordingSeconds)
        assertEquals(GpsQuality.GOOD, d.gpsQuality)
        assertEquals("Grabar: OK salto", d.lastResult)
        assertNull(d.telemetry.storageFreeBytes)
    }

    @Test fun everyCommandRoundTrips() {
        val all = listOf(
            CameraCommand.StartRecording, CameraCommand.StopRecording, CameraCommand.TakePhoto(), CameraCommand.SetVideoSubMode(2),
            CameraCommand.SetPhotoSubMode(3), CameraCommand.SetLens(Lens.FRONT), CameraCommand.SetVideoResolution(252),
            CameraCommand.SetSelfTimer(3), CameraCommand.CycleMode, CameraCommand.PowerOff, CameraCommand.RefreshStatus,
        )
        all.forEachIndexed { i, c -> assertEquals(i.toLong() to c, SyncCodec.decodeCommand(SyncCodec.encodeCommand(i.toLong(), c))) }
        assertNull(SyncCodec.decodeCommand("id=1\ncmd=format_sd".toByteArray()))
    }

    @Test fun resultsKeepTheirMeaning() {
        val rs = listOf(CommandResult.Ok("x"), CommandResult.Rejected(500, "busy"), CommandResult.Unconfirmed("y"), CommandResult.Busy("z"))
        rs.forEach { assertEquals(7L to it, SyncCodec.decodeResult(SyncCodec.encodeResult(7, it))) }
    }

    @Test fun wakeRoundTripsWithAndWithoutTarget() {
        val target = CameraTarget("AA:BB:CC:DD:EE:FF", "X3 7KCMTK")
        assertEquals(42L to target, SyncCodec.decodeWake(SyncCodec.encodeWake(42L, target)))
        assertEquals(43L to null, SyncCodec.decodeWake(SyncCodec.encodeWake(43L, null)))
        assertNull(SyncCodec.decodeWake("addr=AA:BB".toByteArray()))
    }
}
