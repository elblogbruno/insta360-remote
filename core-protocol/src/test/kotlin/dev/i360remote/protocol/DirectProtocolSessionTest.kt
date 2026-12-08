package dev.i360remote.protocol

import dev.i360remote.domain.CameraCommand
import dev.i360remote.domain.CommandResult
import dev.i360remote.domain.ConnectionDiagnostics
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Cámara falsa a nivel de bytes: responde a cada petición según una tabla. */
@OptIn(ExperimentalCoroutinesApi::class)
class DirectProtocolSessionTest {
    private class FakeCamera {
        var recording = false
        var answerStart = true
        /** Simula la cámara ocupada (procesando una foto): no responde a nada. */
        var busy = false
        val received = mutableListOf<Insta360ProtocolCodec.Packet.Message>()
        lateinit var session: DirectProtocolSession

        fun onWrite(frame: ByteArray) {
            val p = Insta360ProtocolCodec.parse(frame.copyOfRange(4, frame.size))
            if (p is Insta360ProtocolCodec.Packet.Sync) session.onNotification(frame)
            if (p !is Insta360ProtocolCodec.Packet.Message) return
            received += p
            if (busy) return
            val body: ByteArray? = when (p.code) {
                MessageCode.GET_CURRENT_CAPTURE_STATUS ->
                    ProtoWriter().message(1) { varint(1, if (recording) 1 else 0) }.toByteArray()
                MessageCode.START_CAPTURE -> if (answerStart) { recording = true; ByteArray(0) } else null
                MessageCode.STOP_CAPTURE -> { recording = false; ByteArray(0) }
                MessageCode.UPLOAD_GPS -> null
                else -> ByteArray(0)
            }
            if (body != null) {
                // Respuesta troceada en 7 bytes para ejercitar el reensamblado.
                Insta360ProtocolCodec.chunk(Insta360ProtocolCodec.message(MessageCode.OK, p.seq, body, 0x80), 7)
                    .forEach { session.onNotification(it) }
            }
        }
    }

    private fun TestScope.newSession(cam: FakeCamera) = DirectProtocolSession(
        scope = backgroundScope,
        writeFrame = { cam.onWrite(it) },
        diagnostics = ConnectionDiagnostics(),
        elapsed = { testScheduler.currentTime },
        config = DirectProtocolSession.Config(responseTimeoutMs = 1_000),
    ).also { cam.session = it }

    @Test fun handshakeReadsStatusAndStartIsConfirmedByPolling() = runTest {
        val cam = FakeCamera()
        val s = newSession(cam)
        s.handshake(authorizationId = "test", syncTime = true)
        assertEquals(false, s.telemetry.value.recording)
        assertTrue(cam.received.any { it.code == MessageCode.CHECK_AUTHORIZATION })
        assertTrue(cam.received.any { it.code == MessageCode.SET_OPTIONS })

        val r = s.execute(CameraCommand.StartRecording)
        assertTrue(r is CommandResult.Ok)
        assertEquals(true, s.telemetry.value.recording)
        s.close()
    }

    @Test fun missingResponseIsUnconfirmedAndNeverResent() = runTest {
        val cam = FakeCamera().apply { answerStart = false }
        val s = newSession(cam)
        s.handshake(null, syncTime = false)
        val r = s.execute(CameraCommand.StartRecording)
        assertTrue(r is CommandResult.Unconfirmed)
        advanceUntilIdle()
        assertEquals(1, cam.received.count { it.code == MessageCode.START_CAPTURE })
        s.close()
    }

    @Test fun gpsUploadIsFireAndForgetWithIncreasingSeq() = runTest {
        val cam = FakeCamera()
        val s = newSession(cam)
        val f = dev.i360remote.domain.GpsFix(1_000, 1.0, 2.0, 3.0, 0.0, 0.0, 5.0, null, 0)
        assertTrue(s.uploadGps(f)); assertTrue(s.uploadGps(f.copy(utcMillis = 2_000)))
        val seqs = cam.received.filter { it.code == MessageCode.UPLOAD_GPS }.map { it.seq }
        assertEquals(2, seqs.size); assertTrue(seqs[1] > seqs[0])
    }

    @Test fun slowPhotoWithUnansweredPollsDoesNotKillTheLink() = runTest {
        val cam = FakeCamera()
        var dead: String? = null
        val s = DirectProtocolSession(
            scope = backgroundScope, writeFrame = { cam.onWrite(it) }, diagnostics = ConnectionDiagnostics(),
            elapsed = { testScheduler.currentTime }, onDead = { dead = it },
            config = DirectProtocolSession.Config(responseTimeoutMs = 1_000, photoTimeoutMs = 8_000, silenceTimeoutMs = 12_000),
        ).also { cam.session = it }
        s.handshake(null, syncTime = false)
        s.startBackground()
        cam.busy = true
        val r = s.execute(CameraCommand.TakePhoto())
        assertTrue(r is CommandResult.Unconfirmed)
        // Durante la foto no se lanzan sondeos que se acumulen.
        assertEquals(0, cam.received.count { it.code == MessageCode.GET_CURRENT_CAPTURE_STATUS && it.seq > 3 })
        cam.busy = false
        testScheduler.advanceTimeBy(10_000)
        assertEquals(null, dead)
        s.close()
    }
}
