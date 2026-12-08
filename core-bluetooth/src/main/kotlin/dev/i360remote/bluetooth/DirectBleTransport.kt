package dev.i360remote.bluetooth

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothProfile
import android.content.Context
import android.os.Build
import dev.i360remote.domain.CameraCapabilities
import dev.i360remote.domain.CameraCommand
import dev.i360remote.domain.CameraTarget
import dev.i360remote.domain.CameraTelemetry
import dev.i360remote.domain.CameraTransport
import dev.i360remote.domain.CommandResult
import dev.i360remote.domain.ConnectionDiagnostics
import dev.i360remote.domain.GpsFix
import dev.i360remote.domain.LinkState
import dev.i360remote.domain.LogKind
import dev.i360remote.domain.TransportKind
import dev.i360remote.protocol.BleUuids
import dev.i360remote.protocol.DirectProtocolSession
import dev.i360remote.protocol.Insta360ProtocolCodec
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Arquitectura B: Android como central GATT contra el servicio BE80 de la cámara.
 * Toda la lógica de protocolo vive en [DirectProtocolSession]; aquí solo hay GATT.
 */
@SuppressLint("MissingPermission")
class DirectBleTransport(
    private val context: Context,
    private val scope: CoroutineScope,
    private val diagnostics: ConnectionDiagnostics,
    private val wakeAdvertiser: WakeAdvertiser,
    private val authorizationId: () -> String?,
    private val syncTime: () -> Boolean,
) : CameraTransport {
    override val kind = TransportKind.DIRECT_BLE
    override val capabilities = CameraCapabilities(
        explicitStartStop = true, statusQueries = true, settings = true, powerOff = true,
        wake = BleSupport.of(context).advertising, gpsStreaming = true, gpsContinuous = false, gpsMinIntervalMs = 100,
    )

    private val _link = MutableStateFlow(LinkState.IDLE)
    override val link: StateFlow<LinkState> = _link.asStateFlow()
    private val _telemetry = MutableStateFlow(CameraTelemetry())
    override val telemetry: StateFlow<CameraTelemetry> = _telemetry.asStateFlow()

    private var gatt: BluetoothGatt? = null
    private var writeChar: BluetoothGattCharacteristic? = null
    private var session: DirectProtocolSession? = null
    private var jobs = mutableListOf<Job>()
    @Volatile private var mtu = 23

    // Android admite una sola operación GATT en vuelo: se serializan con este mutex.
    private val gattOp = Mutex()
    @Volatile private var opResult: CompletableDeferred<Int>? = null
    // Algunas pilas (Pixel) repiten callbacks, p. ej. onConfigureMTU dos veces: solo completa la operación en curso.
    @Volatile private var opName: String? = null

    private fun complete(name: String, status: Int) {
        if (opName == name) opResult?.complete(status)
    }
    @Volatile private var connected: CompletableDeferred<Boolean>? = null

    private val callback = object : BluetoothGattCallback() {
        override fun onConnectionStateChange(g: BluetoothGatt, status: Int, newState: Int) {
            diagnostics.log(LogKind.GATT, "gatt", "Estado conexión=$newState status=$status")
            if (newState == BluetoothProfile.STATE_CONNECTED) {
                connected?.complete(true)
            } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                connected?.complete(false)
                opResult?.complete(-1)
                onLinkDown("Desconectado por la pila BLE (status $status)")
            }
        }

        override fun onMtuChanged(g: BluetoothGatt, newMtu: Int, status: Int) {
            if (status == BluetoothGatt.GATT_SUCCESS) mtu = newMtu
            diagnostics.metrics { it.copy(mtu = mtu) }
            session?.updateLink(mtu = mtu)
            complete("requestMtu", status)
        }

        override fun onServicesDiscovered(g: BluetoothGatt, status: Int) { complete("discoverServices", status) }
        override fun onDescriptorWrite(g: BluetoothGatt, d: BluetoothGattDescriptor, status: Int) { complete("writeCCCD", status) }
        override fun onCharacteristicWrite(g: BluetoothGatt, c: BluetoothGattCharacteristic, status: Int) { complete("write", status) }
        override fun onReadRemoteRssi(g: BluetoothGatt, rssi: Int, status: Int) {
            if (status == BluetoothGatt.GATT_SUCCESS) session?.updateLink(rssi = rssi)
            complete("readRssi", status)
        }

        override fun onCharacteristicChanged(g: BluetoothGatt, c: BluetoothGattCharacteristic, value: ByteArray) {
            if (c.uuid == BleUuids.DIRECT_NOTIFY) session?.onNotification(value)
        }

        @Deprecated("API < 33")
        override fun onCharacteristicChanged(g: BluetoothGatt, c: BluetoothGattCharacteristic) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU && c.uuid == BleUuids.DIRECT_NOTIFY) {
                @Suppress("DEPRECATION") session?.onNotification(c.value ?: return)
            }
        }
    }

    private suspend fun op(name: String, timeoutMs: Long = 5_000, start: (BluetoothGatt) -> Boolean): Int = gattOp.withLock {
        val g = gatt ?: throw IllegalStateException("Sin conexión GATT")
        val d = CompletableDeferred<Int>()
        opResult = d
        opName = name
        if (!start(g)) throw IllegalStateException("$name rechazada por la pila BLE")
        withTimeoutOrNull(timeoutMs) { d.await() } ?: throw IllegalStateException("$name sin respuesta en ${timeoutMs}ms")
    }

    override suspend fun connect(target: CameraTarget) {
        cleanup()
        _telemetry.value = CameraTelemetry()
        val adapter = BleSupport.adapter(context) ?: error("Bluetooth no disponible")
        val device: BluetoothDevice = adapter.getRemoteDevice(target.address)
        _link.value = LinkState.CONNECTING
        val c = CompletableDeferred<Boolean>().also { connected = it }
        diagnostics.log(LogKind.GATT, "gatt", "Conectando a ${target.name} (${target.address})")
        gatt = device.connectGatt(context, false, callback, BluetoothDevice.TRANSPORT_LE)
        if (withTimeoutOrNull(20_000) { c.await() } != true) {
            cleanup(); _link.value = LinkState.IDLE; error("No se pudo conectar a ${target.name}: ¿cámara encendida y en alcance?")
        }
        try {
            op("requestMtu") { it.requestMtu(247) }
            check(op("discoverServices", 10_000) { it.discoverServices() } == BluetoothGatt.GATT_SUCCESS) { "Descubrimiento de servicios fallido" }
            val svc = gatt?.getService(BleUuids.DIRECT_SERVICE) ?: error("La cámara no expone el servicio BE80")
            writeChar = svc.getCharacteristic(BleUuids.DIRECT_WRITE) ?: error("Falta la característica BE81")
            val notifyChar = svc.getCharacteristic(BleUuids.DIRECT_NOTIFY) ?: error("Falta la característica BE82")
            enableNotifications(notifyChar)

            _link.value = LinkState.HANDSHAKING
            val s = DirectProtocolSession(
                scope = scope,
                writeFrame = ::writeFrame,
                diagnostics = diagnostics,
                onDead = { reason -> onLinkDown(reason) },
                config = DirectProtocolSession.Config(modernPhotoFields = target.model in setOf("X4", "X5")),
            )
            session = s
            s.updateLink(mtu = mtu)
            jobs += scope.launch { s.telemetry.collect { _telemetry.value = it } }
            withTimeout(30_000) { s.handshake(authorizationId(), syncTime()) }
            s.startBackground()
            jobs += scope.launch {
                while (isActive) {
                    delay(5_000)
                    runCatching { op("readRssi") { it.readRemoteRssi() } }
                }
            }
            _link.value = LinkState.READY
            diagnostics.log(LogKind.EVENT, "gatt", "Sesión BE80 lista (MTU $mtu)")
        } catch (e: Exception) {
            cleanup()
            _link.value = LinkState.IDLE
            throw e
        }
    }

    private suspend fun enableNotifications(c: BluetoothGattCharacteristic) {
        val g = gatt ?: return
        check(g.setCharacteristicNotification(c, true)) { "setCharacteristicNotification falló" }
        val cccd = c.getDescriptor(BleUuids.CCCD) ?: error("BE82 sin descriptor CCCD")
        val value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
        val status = op("writeCCCD") {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) it.writeDescriptor(cccd, value) == BluetoothGatt.GATT_SUCCESS
            else @Suppress("DEPRECATION") run { cccd.value = value; it.writeDescriptor(cccd) }
        }
        diagnostics.metrics { it.copy(subscriptions = it.subscriptions + ("BE82" to (status == BluetoothGatt.GATT_SUCCESS))) }
        check(status == BluetoothGatt.GATT_SUCCESS) { "No se pudo suscribir a BE82 (status $status)" }
    }

    /** Escribe una trama completa en trozos de MTU-3; [DirectProtocolSession] garantiza un solo escritor. */
    private suspend fun writeFrame(frame: ByteArray) {
        val c = writeChar ?: error("Sin característica de escritura")
        for (chunk in Insta360ProtocolCodec.chunk(frame, (mtu - 3).coerceAtLeast(20))) {
            val status = op("write") {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    it.writeCharacteristic(c, chunk, BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT) == BluetoothGatt.GATT_SUCCESS
                } else @Suppress("DEPRECATION") run {
                    c.writeType = BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
                    c.value = chunk
                    it.writeCharacteristic(c)
                }
            }
            check(status == BluetoothGatt.GATT_SUCCESS) { "Escritura BE81 fallida (status $status)" }
        }
    }

    private fun onLinkDown(reason: String) {
        if (_link.value == LinkState.IDLE || _link.value == LinkState.LOST) return
        diagnostics.log(LogKind.ERROR, "gatt", reason)
        val wasUp = _link.value == LinkState.READY || _link.value == LinkState.HANDSHAKING
        cleanup()
        _link.value = if (wasUp) LinkState.LOST else LinkState.IDLE
    }

    private fun cleanup() {
        jobs.forEach { it.cancel() }
        jobs.clear()
        session?.close()
        session = null
        gatt?.let { runCatching { it.disconnect() }; runCatching { it.close() } }
        gatt = null
        writeChar = null
        mtu = 23
    }

    override suspend fun disconnect() {
        cleanup()
        _link.value = LinkState.IDLE
    }

    override suspend fun execute(command: CameraCommand): CommandResult =
        session?.execute(command) ?: CommandResult.Failed("Sin sesión con la cámara")

    /** Consola de desarrollo: envía un mensaje arbitrario (código + cuerpo protobuf) y devuelve la respuesta. */
    suspend fun rawRequest(code: Int, body: ByteArray): String {
        val s = session ?: return "Sin sesión"
        val r = s.request(dev.i360remote.protocol.CameraCommandEncoder.Request(code, body)) ?: return "Sin respuesta"
        return "status=${r.status} seq=${r.seq} body=${r.body.joinToString(" ") { "%02X".format(it) }}"
    }

    override suspend fun sendGps(fix: GpsFix?): Boolean = fix != null && session?.uploadGps(fix) == true

    override suspend fun wake(target: CameraTarget): CommandResult {
        val suffix = target.serialSuffix ?: return CommandResult.Failed("No se conoce el sufijo de serie de la cámara")
        return wakeAdvertiser.wake(suffix)?.let { CommandResult.Failed(it) } ?: CommandResult.Ok("Baliza emitida durante 20 s")
    }
}
