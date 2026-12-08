package dev.i360remote.protocol

import dev.i360remote.domain.CameraCommand
import dev.i360remote.domain.ConnectionDiagnostics
import dev.i360remote.domain.hexToBytes
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RemoteProtocolSessionTest {
    @Test fun buttonSequenceAdvancesByTwoAndResetsOnSubscribe() = runTest {
        val sent = mutableListOf<ByteArray>()
        val s = RemoteProtocolSession({ sent += it; true }, ConnectionDiagnostics())
        s.execute(CameraCommand.StartRecording)
        s.execute(CameraCommand.CycleMode)
        assertEquals(listOf(0, 2), sent.map { it[4].toInt() })
        s.onSubscribed()
        s.execute(CameraCommand.StopRecording)
        assertEquals(0, sent.last()[4].toInt())
    }

    @Test fun recordingStateComesOnlyFromCameraDisplay() {
        val s = RemoteProtocolSession({ true }, ConnectionDiagnostics())
        assertNull(s.telemetry.value.recording)
        s.onCameraWrite("FE EF FE 10 80 0D 01 0E 46 01 2E 30 30 3A 30 30 3A 30 35".hexToBytes())
        assertEquals(true, s.telemetry.value.recording)
        assertEquals(5L, s.telemetry.value.cameraRecordingSeconds)
        s.onCameraWrite("FE EF FE 10 81 0C 01 1C 5E 00 34 4B 7C 33 30 7C 55 57".hexToBytes())
        assertEquals(false, s.telemetry.value.recording)
        s.onCameraWrite("FE EF FE 07 00 06 33 34 55 51 47 35".hexToBytes())
        assertEquals("34UQG5", s.telemetry.value.serial)
    }
}
