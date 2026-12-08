package dev.i360remote.domain

import dev.i360remote.testing.FakeGpsProvider
import dev.i360remote.testing.MockCameraTransport
import dev.i360remote.testing.fix
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SessionTest {
    private val target = CameraTarget("AA:BB:CC:DD:EE:FF", "X3 7KCMTK")

    private suspend fun TestScope.connected(mock: MockCameraTransport): Pair<CameraSessionManager, CameraController> {
        val s = CameraSessionManager(backgroundScope, ConnectionDiagnostics(), elapsed = { testScheduler.currentTime })
        s.attach(mock)
        s.connect(target)
        advanceTimeBy(1_000); runCurrent()
        return s to CameraController(s, elapsed = { testScheduler.currentTime }, confirmTimeoutMs = 2_000)
    }

    @Test fun stateMachineRejectsIllegalTransitions() {
        val rejected = mutableListOf<Pair<ConnectionState, ConnectionState>>()
        val m = ConnectionStateMachine { a, b -> rejected += a to b }
        assertFalse(m.transition(ConnectionState.RECORDING))
        assertTrue(m.transition(ConnectionState.CONNECTING))
        assertTrue(m.transition(ConnectionState.HANDSHAKING))
        assertTrue(m.transition(ConnectionState.READY))
        assertTrue(m.transition(ConnectionState.RECORDING))
        assertFalse(m.transition(ConnectionState.HANDSHAKING))
        assertEquals(ConnectionState.RECORDING, m.state.value)
        assertEquals(2, rejected.size)
        // Todos los estados tienen salida definida.
        assertEquals(ConnectionState.entries.toSet(), ConnectionStateMachine.ALLOWED.keys)
    }

    @Test fun connectsAndRecordsOnlyWhenCameraConfirms() = runTest {
        val mock = MockCameraTransport()
        val (s, c) = connected(mock)
        assertEquals(ConnectionState.READY, s.state.value.connection)
        val r = c.execute(CameraCommand.StartRecording)
        assertTrue(r is CommandResult.Ok)
        runCurrent()
        assertEquals(ConnectionState.RECORDING, s.state.value.connection)
        s.disconnect()
    }

    @Test fun unconfirmedStartIsNotResent() = runTest {
        val mock = MockCameraTransport(confirmRecording = false)
        val (s, c) = connected(mock)
        val r = c.execute(CameraCommand.StartRecording)
        assertTrue(r is CommandResult.Unconfirmed)
        assertEquals(1, mock.executed.count { it == CameraCommand.StartRecording })
        assertEquals(ConnectionState.READY, s.state.value.connection)
        s.disconnect()
    }

    @Test fun duplicateTapsAreRejectedWhileInFlight() = runTest {
        val mock = MockCameraTransport()
        val (s, c) = connected(mock)
        val first = async { c.execute(CameraCommand.StartRecording) }
        runCurrent()
        val second = c.execute(CameraCommand.StartRecording)
        assertTrue(second is CommandResult.Busy)
        assertTrue(first.await() is CommandResult.Ok)
        // Ya grabando: un nuevo "grabar" no se envía.
        assertTrue(c.execute(CameraCommand.StartRecording) is CommandResult.Ok)
        assertEquals(1, mock.executed.count { it == CameraCommand.StartRecording })
        s.disconnect()
    }

    @Test fun toggleIsNeverSentWithUnknownRecordingState() = runTest {
        val mock = MockCameraTransport(capabilities = MockCameraTransport.REMOTE_LIKE)
        val (s, c) = connected(mock)
        mock.telemetry.value = mock.telemetry.value.copy(recording = null)
        runCurrent()
        val r = c.execute(CameraCommand.StartRecording)
        assertTrue(r is CommandResult.Unconfirmed)
        assertTrue(mock.executed.isEmpty())
        s.disconnect()
    }

    @Test fun reconnectsWithBackoffAndKeepsRecordingState() = runTest {
        val mock = MockCameraTransport(failConnects = 2)
        val s = CameraSessionManager(backgroundScope, ConnectionDiagnostics(), elapsed = { testScheduler.currentTime })
        s.attach(mock)
        s.connect(target)
        advanceTimeBy(500); runCurrent()
        assertEquals(ConnectionState.RECONNECTING, s.state.value.connection)
        advanceTimeBy(10_000); runCurrent()
        assertEquals(3, mock.connectAttempts)
        assertEquals(ConnectionState.READY, s.state.value.connection)

        // La cámara graba, el enlace cae, y al volver se recupera RECORDING sin enviar nada.
        mock.telemetry.value = mock.telemetry.value.copy(recording = true)
        runCurrent()
        assertEquals(ConnectionState.RECORDING, s.state.value.connection)
        mock.dropLink(); runCurrent()
        assertEquals(ConnectionState.RECONNECTING, s.state.value.connection)
        advanceTimeBy(5_000); runCurrent()
        assertEquals(ConnectionState.RECORDING, s.state.value.connection)
        assertTrue(mock.executed.isEmpty())
        s.disconnect()
        assertEquals(ConnectionState.DISCONNECTED, s.state.value.connection)
    }

    @Test fun streamerSendsOnlyFreshUniqueFixesWhileRecording() = runTest {
        val mock = MockCameraTransport()
        val (s, c) = connected(mock)
        val gps = FakeGpsProvider()
        val st = TelemetryStreamer(backgroundScope, s, gps, elapsed = { testScheduler.currentTime }, intervalMs = 1_000)
        val now = testScheduler.currentTime

        st.offer(fix(utc = 1_000, received = now))
        assertTrue("sin grabar, el transporte directo no recibe GPS", mock.gpsSent.isEmpty())

        c.execute(CameraCommand.StartRecording)
        val t = testScheduler.currentTime
        st.offer(fix(utc = 2_000, received = t))
        st.offer(fix(utc = 2_000, received = t)) // duplicada
        advanceTimeBy(300)
        st.offer(fix(utc = 2_300, received = testScheduler.currentTime)) // demasiado pronto
        advanceTimeBy(5_000)
        st.offer(fix(utc = 3_000, received = t)) // obsoleta (recibida hace >3 s)
        st.offer(fix(utc = 8_000, received = testScheduler.currentTime))
        assertEquals(listOf(2_000L, 8_000L), mock.gpsSent.map { it!!.utcMillis })
        assertEquals(1, st.stats.value.skippedStale)
        s.disconnect()
    }

    @Test fun recordingSessionOpensAndClosesOnConfirmedState() = runTest {
        val mock = MockCameraTransport()
        val (s, c) = connected(mock)
        val gps = FakeGpsProvider()
        val rec = object : SessionRecorder {
            val points = mutableListOf<GpsFix>(); var ended = false
            override suspend fun begin(cameraName: String?, transport: TransportKind?, startUtc: Long) = 7L
            override suspend fun point(sessionId: Long, fix: GpsFix) { points += fix }
            override suspend fun end(sessionId: Long, endUtc: Long, stats: ActivityStats) { ended = true }
        }
        val m = RecordingSessionManager(backgroundScope, s, gps, rec, nowUtc = { 0 })
        m.start(); runCurrent()
        gps.emit(fix(1)); runCurrent()
        assertTrue(rec.points.isEmpty())
        c.execute(CameraCommand.StartRecording); runCurrent()
        assertEquals(7L, m.activity.value.sessionId)
        gps.emit(fix(1_000, lat = 40.0)); gps.emit(fix(2_000, lat = 40.001)); runCurrent()
        assertEquals(2, rec.points.size)
        assertEquals(111.2, m.activity.value.distanceM, 0.5)
        c.execute(CameraCommand.StopRecording); runCurrent()
        assertTrue(rec.ended)
        s.disconnect()
    }
}
