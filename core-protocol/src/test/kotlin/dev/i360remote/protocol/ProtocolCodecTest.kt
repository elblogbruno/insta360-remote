package dev.i360remote.protocol

import dev.i360remote.domain.CameraTelemetry
import dev.i360remote.domain.GpsFix
import dev.i360remote.domain.Lens
import dev.i360remote.domain.hexToBytes
import dev.i360remote.domain.toHex
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

class ProtocolCodecTest {
    private fun hex(s: String) = s.hexToBytes()

    // ---------------------------------------------------------------- protobuf

    @Test fun varintAndRoundTrip() {
        val b = ProtoWriter().varint(1, 300).string(2, "hola").varint(3, -1L).toByteArray()
        assertEquals("08 AC 02 12 04 68 6F 6C 61 18 FF FF FF FF FF FF FF FF FF 01", b.toHex())
        val m = ProtoReader.parse(b)
        assertEquals(300L, m.long(1)); assertEquals("hola", m.string(2)); assertEquals(-1L, m.long(3))
    }

    @Test fun repeatedPackedAndUnpackedAreBothDecoded() {
        assertEquals(listOf(40L, 41L), ProtoReader.parse(hex("08 28 08 29")).longs(1))
        assertEquals(listOf(31L), ProtoReader.parse(hex("0a 01 1f")).longs(1))
    }

    // ---------------------------------------------------------------- framing

    @Test fun keepAliveAndSyncFrames() {
        assertEquals("07 00 00 00 05 00 00", Insta360ProtocolCodec.frame(Insta360ProtocolCodec.KEEPALIVE_PAYLOAD).toHex())
        val sync = Insta360ProtocolCodec.frame(Insta360ProtocolCodec.SYNC_PAYLOAD)
        assertEquals(17, sync.size); assertEquals("syNceNdinS", String(sync, 7, 10))
    }

    /** Cabecera idéntica a la del UPLOAD_GPS que envía la app Garmin oficial (seq 0xFF). */
    @Test fun messageHeaderMatchesGarminCapture() {
        val body = ByteArray(55)
        val f = Insta360ProtocolCodec.message(MessageCode.UPLOAD_GPS, 0xFF, body)
        assertEquals("47 00 00 00 04 00 00 35 00 02 FF 00 00 80 00 00", f.copyOfRange(0, 16).toHex())
    }

    @Test fun assemblerJoinsSplitAndBatchedFrames() {
        val a = Insta360ProtocolCodec.message(200, 7, hex("08 01"))
        val b = Insta360ProtocolCodec.frame(Insta360ProtocolCodec.KEEPALIVE_PAYLOAD)
        val all = a + b
        val asm = FrameAssembler()
        val out = Insta360ProtocolCodec.chunk(all, 5).flatMap { asm.push(it) }
        assertEquals(2, out.size)
        val m = Insta360ProtocolCodec.parse(out[0]) as Insta360ProtocolCodec.Packet.Message
        assertEquals(200, m.code); assertEquals(7, m.seq); assertEquals("08 01", m.body.toHex())
        assertEquals(Insta360ProtocolCodec.Packet.KeepAlive, Insta360ProtocolCodec.parse(out[1]))
    }

    @Test fun assemblerRecoversFromGarbageLength() {
        val asm = FrameAssembler()
        assertTrue(asm.push(hex("FF FF FF FF 01 02")).isEmpty())
        assertEquals(1, asm.desyncs)
        assertEquals(1, asm.push(Insta360ProtocolCodec.frame(Insta360ProtocolCodec.KEEPALIVE_PAYLOAD)).size)
    }

    @Test fun chunkSplitsAtMtu() {
        val chunks = Insta360ProtocolCodec.chunk(ByteArray(50) { it.toByte() }, 20)
        assertEquals(listOf(20, 20, 10), chunks.map { it.size })
    }

    @Test fun notificationParseFromOneRsCapture() {
        // samhaa/insta360-ble-api: notificación CURRENT_CAPTURE_STATUS capturada en una ONE RS.
        val p = Insta360ProtocolCodec.parse(hex("04 00 00 10 20 02 ff 8a 43 f4 00 00 08 01 10 00 1a 00")) as Insta360ProtocolCodec.Packet.Message
        assertTrue(p.isNotification)
        assertEquals(MessageCode.NOTIFY_CAPTURE_STATUS, p.code)
        val t = CameraResponseDecoder.captureStatus(p.body, CameraTelemetry())
        assertEquals(true, t.recording); assertEquals(1, t.captureState)
    }

    // ---------------------------------------------------------------- comandos (bytes observados)

    @Test fun commandBodiesMatchObservedTraffic() {
        assertEquals("08 01", CameraCommandEncoder.startCapture().body.toHex())
        assertEquals(0, CameraCommandEncoder.stopCapture().body.size)
        assertEquals("08 29 12 00", CameraCommandEncoder.setVideoSubMode(0).body.toHex())
        assertEquals("08 29 12 03 C8 02 02", CameraCommandEncoder.setVideoSubMode(2).body.toHex())
        assertEquals("08 28 12 03 C0 02 03", CameraCommandEncoder.setPhotoSubMode(3).body.toHex())
        // cmdSet5k30 de la app Garmin para One R/X3.
        assertEquals("0A 01 1F 12 03 F8 01 0A 18 07", CameraCommandEncoder.setVideoResolution(10).body.toHex())
        assertEquals("08 28 08 29", CameraCommandEncoder.getOptions(40, 41).body.toHex())
        assertEquals("08 03", CameraCommandEncoder.setActiveSensor(Lens.DUAL_360).body.toHex())
        assertEquals("20 03 30 03", CameraCommandEncoder.takePicture(null, modernFields = true).body.toHex())
        assertEquals(0, CameraCommandEncoder.takePicture(null, modernFields = false).body.size)
    }

    @Test fun legacyX3ModeFramesMatchGarmin() {
        // Cuerpos de cmdSetHDR / cmdSetBullet / cmdSetTL (columna X3/X2/ONE X de la app Garmin).
        assertEquals("0A 01 1F 12 03 F8 01 15 18 07", CameraCommandEncoder.configureLegacyVideoMode(21, Photography.FM_NORMAL_VIDEO).body.toHex())
        assertEquals("0A 01 1F 12 03 F8 01 0D 18 04", CameraCommandEncoder.configureLegacyVideoMode(13, Photography.FM_HIGH_FRAME_RATE).body.toHex())
        assertEquals("0A 01 1F 12 03 F8 01 0A 18 02", CameraCommandEncoder.configureLegacyVideoMode(10, Photography.FM_MOBILE_TIMELAPSE).body.toHex())
        // cmdStartRec / cmdStopRec con los bytes que Garmin parchea para HDR (03) y bullet time (02).
        assertEquals("08 03", CameraCommandEncoder.startCapture(CameraCommandEncoder.CAPTURE_HDR).body.toHex())
        assertEquals("10 01", CameraCommandEncoder.stopCapture(CameraCommandEncoder.CAPTURE_NORMAL).body.toHex())
        assertEquals("10 02", CameraCommandEncoder.stopCapture(CameraCommandEncoder.CAPTURE_BULLETTIME).body.toHex())
        // cmdSetPhotoHDR sin GPS: modo AEB + aeb_ev_bias literal; cmdSetNightShot: modo 4.
        assertEquals("08 01 1A 03 27 00 4E", CameraCommandEncoder.takePicture(null, false, CameraCommandEncoder.PICTURE_AEB).body.toHex())
        assertEquals("08 04", CameraCommandEncoder.takePicture(null, false, CameraCommandEncoder.PICTURE_AEB_NIGHT).body.toHex())
    }

    // ---------------------------------------------------------------- GPS

    private val fix = GpsFix(
        utcMillis = 1_767_268_800_998, latitude = -33.5, longitude = -70.25, altitudeM = 520.5,
        speedMps = 12.5, bearingDeg = 270.0, horizontalAccuracyM = 3.0, satellites = 10, receivedElapsedMillis = 0,
    )

    @Test fun uploadGpsStructLayout() {
        val s = GpsPacketEncoder.uploadGpsStruct(fix)
        assertEquals(53, s.size)
        val b = ByteBuffer.wrap(s).order(ByteOrder.LITTLE_ENDIAN)
        assertEquals(1_767_268_800L, b.getLong(0))
        assertEquals(998, b.getShort(8).toInt())
        assertEquals('A'.code.toByte(), s[10])
        assertEquals(33.5, b.getDouble(11), 0.0); assertEquals('S'.code.toByte(), s[19])
        assertEquals(70.25, b.getDouble(20), 0.0); assertEquals('W'.code.toByte(), s[28])
        assertEquals(12.5, b.getDouble(29), 0.0); assertEquals(270.0, b.getDouble(37), 0.0); assertEquals(520.5, b.getDouble(45), 0.0)
        // Trama completa = 0x47 bytes, como la de la app Garmin.
        val req = CameraCommandEncoder.uploadGps(fix)
        assertEquals("0A 35", req.body.copyOfRange(0, 2).toHex())
        assertEquals(0x47, Insta360ProtocolCodec.message(req.code, 1, req.body).size)
    }

    @Test fun photoGpsMetadataMatchesGarminHeader() {
        val body = CameraCommandEncoder.takePicture(fix, modernFields = false).body
        assertEquals("12 2D 5A 18", body.copyOfRange(0, 4).toHex())
        assertEquals(2 + 0x2D, body.size)
    }

    /** Ejemplo trabajado de TheAngryRaven/insta360-ble-gps-spec (X4). */
    @Test fun nmeaWorkedExampleIsByteExact() {
        val f = GpsFix(1_767_268_800_000, 40.0, -74.0, null, 0.0, 0.0, 3.0, null, 0)
        assertEquals("$" + "GNRMC,120000.000,A,4000.0000,N,-7400.0000,E,0.00,0.00,010126,0.0,W,A,V*6E", GpsPacketEncoder.rmcSentence(f, 0))
        val expected = hex(
            "FC EF FE 83 00 52 2C 32 36 2E 37 2C 07 2C 24 47 4E 52 4D 43 2C 31 32 30 30 30 30 2E 30 30 30 2C 41 2C " +
                "34 30 30 30 2E 30 30 30 30 2C 4E 2C 2D 37 34 30 30 2E 30 30 30 30 2C 45 2C 30 2E 30 30 2C 30 2E 30 30 2C " +
                "30 31 30 31 32 36 2C 30 2E 30 2C 57 2C 41 2C 56 2A 36 45",
        )
        assertArrayEquals(expected, GpsPacketEncoder.remoteGpsFrame(f, 0))
    }

    @Test fun nmeaWithoutFixIsVoidAndHasNoCoordinates() {
        val s = GpsPacketEncoder.rmcSentence(null, 1_767_268_800_000)
        assertTrue(s.startsWith("\$GNRMC,120000.000,V,,,,E,"))
        val cs = s.substringAfter('*').toInt(16)
        assertEquals(GpsPacketEncoder.nmeaChecksum(s.substring(1, s.indexOf('*'))), cs)
    }

    @Test fun degreesToDegreeMinutes() {
        assertEquals(4030.0, GpsPacketEncoder.degMin(40.5), 1e-9)
        assertEquals(-7415.0, GpsPacketEncoder.degMin(-74.25), 1e-9)
    }

    // ---------------------------------------------------------------- mando CE80

    @Test fun remoteButtonsMatchEsp32() {
        assertEquals("FC EF FE 86 00 03 01 02 00", RemoteProtocol.button(0, RemoteProtocol.BTN_SHUTTER).toHex())
        assertEquals("FC EF FE 86 04 03 01 00 03", RemoteProtocol.button(4, RemoteProtocol.BTN_POWER, RemoteProtocol.STATE_HELD).toHex())
    }

    @Test fun wakeBeaconMatchesX4Capture() {
        val m = RemoteProtocol.wakeManufacturerData("34UQG5")
        assertEquals("02 15 09 4F 52 42 49 54 09 FF 0F 00 33 34 55 51 47 35 00 00 00 00 E4 01", m.toHex())
        // Flags(3) + [len, 0xFF, company(2)] + datos = 31 bytes: cabe justo en un anuncio legacy.
        assertEquals(31, 3 + 4 + m.size)
    }

    @Test fun remoteDisplayStrings() {
        fun text(h: String) = RemoteProtocol.displayText(RemoteProtocol.parseInbound(hex(h))!!)
        assertEquals("4K|30|UW", text("FE EF FE 10 81 0C 01 1C 5E 00 34 4B 7C 33 30 7C 55 57"))
        assertEquals("13h09m", text("FE EF FE 10 80 0B 01 12 46 01 20 31 33 68 30 39 6D"))
        val rec = text("FE EF FE 10 80 0D 01 0E 46 01 2E 30 30 3A 30 30 3A 30 35")!!
        assertEquals(5L, RemoteProtocol.recordingSeconds(rec))
        assertNull(RemoteProtocol.recordingSeconds("4K|30|UW"))
    }

    // ---------------------------------------------------------------- decodificador

    @Test fun decodesX5Notifications() {
        val bat = CameraResponseDecoder.batteryUpdate(hex("0a 06 08 01 10 31 20 00"), CameraTelemetry())
        assertEquals(49, bat.batteryPercent); assertEquals(true, bat.charging)
        val mode = CameraResponseDecoder.submodeChange(hex("08 64 10 00 18 03"), CameraTelemetry())
        assertEquals(0, mode.mode?.videoSubMode); assertEquals(Lens.DUAL_360, mode.mode?.lens); assertTrue(mode.mode!!.isVideo)
        val err = CameraResponseDecoder.error(hex("12 0f") + "camera is busy.".toByteArray())
        assertEquals("camera is busy.", err?.message)
    }

    @Test fun decodesOptionsResponse() {
        val battery = ProtoWriter().varint(2, 76).toByteArray()
        val storage = ProtoWriter().varint(2, 5_000_000_000).varint(3, 64_000_000_000).toByteArray()
        val body = ProtoWriter().repeatedVarint(1, listOf(11, 20, 41))
            .message(2) { bytes(11, battery); bytes(20, storage); varint(41, 0) }.toByteArray()
        val t = CameraResponseDecoder.options(body, CameraTelemetry())
        assertEquals(76, t.batteryPercent); assertEquals(5_000_000_000, t.storageFreeBytes); assertEquals(0, t.cardState)
        assertEquals(0, t.mode?.videoSubMode)
    }

    @Test fun emptyCaptureStatusMeansIdle() {
        val t = CameraResponseDecoder.captureStatus(ByteArray(0), CameraTelemetry(recording = true))
        assertEquals(false, t.recording); assertEquals(0, t.captureState)
    }
}
