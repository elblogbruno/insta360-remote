package dev.i360remote.bluetooth

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattCharacteristic.PERMISSION_READ
import android.bluetooth.BluetoothGattCharacteristic.PERMISSION_WRITE
import android.bluetooth.BluetoothGattCharacteristic.PROPERTY_NOTIFY
import android.bluetooth.BluetoothGattCharacteristic.PROPERTY_READ
import android.bluetooth.BluetoothGattCharacteristic.PROPERTY_WRITE
import android.bluetooth.BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothGattServer
import android.bluetooth.BluetoothGattServerCallback
import android.bluetooth.BluetoothGattService
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.le.AdvertiseCallback
import android.bluetooth.le.AdvertiseData
import android.bluetooth.le.AdvertiseSettings
import android.content.Context
import android.os.Build
import android.os.ParcelUuid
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
import dev.i360remote.protocol.RemoteProtocol
import dev.i360remote.protocol.RemoteProtocolSession
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Arquitectura A: Android emula el "Insta360 GPS Remote". La cámara es la central: se conecta a
 * nuestro servidor GATT CE80, se suscribe a CE82 y nos escribe estado en CE81.
 *
 * Requisitos: modo periférico BLE y que la cámara tenga emparejado este "mando" (menú de la cámara).
 */
@SuppressLint("MissingPermission")
class GpsRemoteTransport(
    private val context: Context,
    private val scope: CoroutineScope,
    private val diagnostics: ConnectionDiagnostics,
    private val wakeAdvertiser: WakeAdvertiser,
    private val waitForCameraMs: Long = 120_000,
) : CameraTransport {
    override val kind = TransportKind.GPS_REMOTE
    override val capabilities = CameraCapabilities(
        explicitStartStop = false, statusQueries = false, settings = false, powerOff = true,
        wake = true, gpsStreaming = true, gpsContinuous = true, gpsMinIntervalMs = 100,
    )

    private val _link = MutableStateFlow(LinkState.IDLE)
    override val link: StateFlow<LinkState> = _link.asStateFlow()
    private val _telemetry = MutableStateFlow(CameraTelemetry())
    override val telemetry: StateFlow<CameraTelemetry> = _telemetry.asStateFlow()

    private var server: BluetoothGattServer? = null
    private var notifyChar: BluetoothGattCharacteristic? = null
    @Volatile private var camera: BluetoothDevice? = null
    private val advCallbacks = mutableListOf<AdvertiseCallback>()
    private var previousAdapterName: String? = null
    private var mirror: Job? = null
    private val notifyLock = Mutex()
    @Volatile private var notifySent: CompletableDeferred<Int>? = null
    @Volatile private var serviceAdded: CompletableDeferred<Int>? = null
    @Volatile private var subscribed: CompletableDeferred<Unit>? = null

    private val session = RemoteProtocolSession(notify = ::notifyCamera, diagnostics = diagnostics)

    private val callback = object : BluetoothGattServerCallback() {
        override fun onServiceAdded(status: Int, service: BluetoothGattService) { serviceAdded?.complete(status) }

        override fun onConnectionStateChange(device: BluetoothDevice, status: Int, newState: Int) {
            diagnostics.log(LogKind.GATT, "server", "${device.address} estado=$newState status=$status")
            if (newState == BluetoothProfile.STATE_CONNECTED) {
                camera = device
                _link.value = LinkState.CONNECTING
            } else if (newState == BluetoothProfile.STATE_DISCONNECTED && device == camera) {
                camera = null
                notifySent?.complete(-1)
                if (_link.value != LinkState.IDLE) _link.value = LinkState.LOST
            }
        }

        override fun onCharacteristicWriteRequest(
            device: BluetoothDevice, requestId: Int, c: BluetoothGattCharacteristic,
            preparedWrite: Boolean, responseNeeded: Boolean, offset: Int, value: ByteArray,
        ) {
            if (responseNeeded) server?.sendResponse(device, requestId, BluetoothGatt.GATT_SUCCESS, offset, value)
            if (c.uuid == BleUuids.REMOTE_CAMERA_WRITE) {
                camera = device
                session.onCameraWrite(value)
                if (subscribed?.isCompleted == false) {
                    diagnostics.log(LogKind.GATT, "server", "La cámara ya escribe en CE81 (enlace activo)")
                    subscribed?.complete(Unit)
                }
            } else {
                diagnostics.log(LogKind.RX, c.uuid.toString().substring(4, 8), "Escritura", value)
            }
        }

        override fun onCharacteristicReadRequest(device: BluetoothDevice, requestId: Int, offset: Int, c: BluetoothGattCharacteristic) {
            val v = staticValues[c.uuid] ?: ByteArray(0)
            diagnostics.log(LogKind.GATT, "server", "Lectura ${c.uuid.toString().substring(4, 8)}")
            server?.sendResponse(device, requestId, BluetoothGatt.GATT_SUCCESS, offset, v.copyOfRange(minOf(offset, v.size), v.size))
        }

        override fun onDescriptorWriteRequest(
            device: BluetoothDevice, requestId: Int, d: BluetoothGattDescriptor,
            preparedWrite: Boolean, responseNeeded: Boolean, offset: Int, value: ByteArray,
        ) {
            if (responseNeeded) server?.sendResponse(device, requestId, BluetoothGatt.GATT_SUCCESS, offset, value)
            if (d.uuid == BleUuids.CCCD && d.characteristic.uuid == BleUuids.REMOTE_NOTIFY) {
                val on = value.isNotEmpty() && value[0].toInt() != 0
                diagnostics.metrics { it.copy(subscriptions = it.subscriptions + ("CE82" to on)) }
                diagnostics.log(LogKind.GATT, "server", "La cámara ${if (on) "activa" else "desactiva"} notificaciones CE82")
                if (on && subscribed?.isCompleted == false) {
                    session.onSubscribed()
                    subscribed?.complete(Unit)
                }
            }
        }

        override fun onNotificationSent(device: BluetoothDevice, status: Int) { notifySent?.complete(status) }
        override fun onMtuChanged(device: BluetoothDevice, mtu: Int) {
            diagnostics.metrics { it.copy(mtu = mtu) }
            _telemetry.value = _telemetry.value.copy(mtu = mtu)
        }
    }

    private val staticValues = mapOf(
        BleUuids.REMOTE_INFO to RemoteProtocol.REMOTE_INFO_VALUE,
        BleUuids.remoteSecondary("ffd1") to "Insta360 GPS Remote".toByteArray(),
        BleUuids.remoteSecondary("ffd2") to "1.0.0".toByteArray(),
        BleUuids.remoteSecondary("ffd3") to RemoteProtocol.SECONDARY_FFD3,
        BleUuids.remoteSecondary("ffd4") to RemoteProtocol.SECONDARY_FFD4,
    )

    override suspend fun connect(target: CameraTarget) {
        disconnect()
        val manager = context.getSystemService(BluetoothManager::class.java) ?: error("Bluetooth no disponible")
        val adv = manager.adapter?.bluetoothLeAdvertiser ?: error("Este dispositivo no soporta modo periférico BLE: usa Control directo")
        val srv = manager.openGattServer(context, callback) ?: error("No se pudo abrir el servidor GATT")
        server = srv
        addService(srv, buildRemoteService())
        addService(srv, buildSecondaryService())

        session.onSubscribed()
        subscribed = CompletableDeferred()
        _link.value = LinkState.ADVERTISING
        applyRemoteAdapterName(manager.adapter)
        startAdvertising(adv, target)
        diagnostics.log(LogKind.EVENT, "remote", "Esperando a que ${target.name} se conecte al mando emulado")

        val ok = withTimeoutOrNull(waitForCameraMs) { subscribed?.await() } != null
        stopAdvertising()
        if (!ok) {
            disconnect()
            error("La cámara no se conectó al mando emulado en ${waitForCameraMs / 1000} s (¿emparejado en el menú de la cámara?)")
        }
        _link.value = LinkState.HANDSHAKING
        mirror = scope.launch { session.telemetry.collect { t -> _telemetry.value = t.copy(mtu = _telemetry.value.mtu) } }
        // La cámara envía su serie (0x07) y la pantalla (0x10) en cuanto se suscribe.
        withTimeoutOrNull(3_000) { session.telemetry.first { it.serial != null || it.remoteDisplay != null } }
        _link.value = LinkState.READY
    }

    private suspend fun addService(srv: BluetoothGattServer, svc: BluetoothGattService) {
        val d = CompletableDeferred<Int>().also { serviceAdded = it }
        check(srv.addService(svc)) { "addService(${svc.uuid}) rechazado" }
        check(withTimeoutOrNull(3_000) { d.await() } == BluetoothGatt.GATT_SUCCESS) { "Servicio ${svc.uuid} no añadido" }
    }

    private fun buildRemoteService() = BluetoothGattService(BleUuids.REMOTE_SERVICE, BluetoothGattService.SERVICE_TYPE_PRIMARY).apply {
        addCharacteristic(BluetoothGattCharacteristic(BleUuids.REMOTE_CAMERA_WRITE, PROPERTY_WRITE or PROPERTY_WRITE_NO_RESPONSE, PERMISSION_WRITE))
        val n = BluetoothGattCharacteristic(BleUuids.REMOTE_NOTIFY, PROPERTY_NOTIFY, PERMISSION_READ)
        n.addDescriptor(BluetoothGattDescriptor(BleUuids.CCCD, BluetoothGattDescriptor.PERMISSION_READ or BluetoothGattDescriptor.PERMISSION_WRITE))
        addCharacteristic(n)
        notifyChar = n
        addCharacteristic(BluetoothGattCharacteristic(BleUuids.REMOTE_INFO, PROPERTY_READ, PERMISSION_READ))
    }

    /** Servicio secundario D0FF tal como lo expone el ESP32 probado con la X3. */
    private fun buildSecondaryService() = BluetoothGattService(BleUuids.REMOTE_SECONDARY_SERVICE, BluetoothGattService.SERVICE_TYPE_PRIMARY).apply {
        listOf("ffd1", "ffd2", "ffd3", "ffd4", "ffd5", "fff1", "ffe0").forEach {
            addCharacteristic(BluetoothGattCharacteristic(BleUuids.remoteSecondary(it), PROPERTY_READ, PERMISSION_READ))
        }
        listOf("ffd8", "fff2").forEach {
            addCharacteristic(BluetoothGattCharacteristic(BleUuids.remoteSecondary(it), PROPERTY_WRITE, PERMISSION_WRITE))
        }
    }

    /**
     * La Insta360 filtra mandos en su menú "Bluetooth Remote" por el nombre "Insta360 GPS Remote"
     * además del servicio CE80. Cambiamos temporalmente el nombre del adaptador y lo restauramos al parar.
     */
    private suspend fun applyRemoteAdapterName(adapter: android.bluetooth.BluetoothAdapter?) {
        adapter ?: return
        val current = runCatching { adapter.name }.getOrNull()
        if (current != null && current != REMOTE_DEVICE_NAME) {
            if (previousAdapterName == null) previousAdapterName = current
            val ok = runCatching { adapter.setName(REMOTE_DEVICE_NAME) }.getOrDefault(false)
            if (ok) {
                repeat(10) {
                    if (runCatching { adapter.name }.getOrNull() == REMOTE_DEVICE_NAME) return@repeat
                    delay(50)
                }
            } else {
                diagnostics.log(LogKind.ERROR, "adv", "Android no permitió cambiar el nombre BT a '$REMOTE_DEVICE_NAME' (sigue siendo '$current')")
            }
        }
        diagnostics.log(LogKind.EVENT, "adv", "Nombre BT para anuncio: '${runCatching { adapter.name }.getOrNull() ?: "?"}'")
    }

    private fun restoreAdapterName() {
        val prev = previousAdapterName ?: return
        previousAdapterName = null
        runCatching { BleSupport.adapter(context)?.setName(prev) }
    }

    /**
     * Dos anuncios: (1) CE80 + nombre "Insta360 GPS Remote" en el paquete principal (28 bytes <= 31),
     * con respaldo en scanResponse si el nombre local supera el límite; (2) la baliza ORBIT conectable,
     * con la que una cámara ya emparejada despierta y se reconecta.
     */
    private fun startAdvertising(adv: android.bluetooth.le.BluetoothLeAdvertiser, target: CameraTarget) {
        fun start(data: AdvertiseData, scan: AdvertiseData?, label: String, onTooLarge: (() -> Unit)? = null) {
            val cb = object : AdvertiseCallback() {
                override fun onStartFailure(errorCode: Int) {
                    if (errorCode == ADVERTISE_FAILED_DATA_TOO_LARGE && onTooLarge != null) {
                        diagnostics.log(LogKind.EVENT, "adv", "$label superó 31 bytes; reintentando con nombre en scanResponse")
                        onTooLarge()
                    } else {
                        diagnostics.log(LogKind.ERROR, "adv", "$label: fallo $errorCode")
                    }
                }
                override fun onStartSuccess(settingsInEffect: AdvertiseSettings) { diagnostics.log(LogKind.EVENT, "adv", "$label activo") }
            }
            advCallbacks += cb
            if (scan == null) adv.startAdvertising(wakeAdvertiser.settings, data, cb)
            else adv.startAdvertising(wakeAdvertiser.settings, data, scan, cb)
        }
        val primaryWithName = AdvertiseData.Builder()
            .addServiceUuid(ParcelUuid(BleUuids.REMOTE_SERVICE))
            .setIncludeDeviceName(true)
            .build()
        val fallbackData = AdvertiseData.Builder()
            .addServiceUuid(ParcelUuid(BleUuids.REMOTE_SERVICE))
            .setIncludeDeviceName(false)
            .build()
        val fallbackScan = AdvertiseData.Builder()
            .setIncludeDeviceName(true)
            .build()
        start(
            data = primaryWithName,
            scan = null,
            label = "Anuncio de mando (CE80 + nombre)",
            onTooLarge = { start(fallbackData, fallbackScan, "Anuncio de mando (CE80 + scanResp)") },
        )
        val suffix = target.serialSuffix
        if (suffix != null && BleSupport.of(context).multipleAdvertising) {
            start(wakeAdvertiser.beaconData(suffix), null, "Baliza ORBIT $suffix")
        }
    }

    private fun stopAdvertising() {
        val adv = BleSupport.adapter(context)?.bluetoothLeAdvertiser
        advCallbacks.forEach { cb -> runCatching { adv?.stopAdvertising(cb) } }
        advCallbacks.clear()
        restoreAdapterName()
    }

    companion object {
        const val REMOTE_DEVICE_NAME = "Insta360 GPS Remote"
    }

    private suspend fun notifyCamera(value: ByteArray): Boolean = notifyLock.withLock {
        val srv = server ?: return false
        val dev = camera ?: return false
        val c = notifyChar ?: return false
        val d = CompletableDeferred<Int>().also { notifySent = it }
        val started = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            srv.notifyCharacteristicChanged(dev, c, false, value) == BluetoothGatt.GATT_SUCCESS
        } else @Suppress("DEPRECATION") run {
            c.value = value
            srv.notifyCharacteristicChanged(dev, c, false)
        }
        started && withTimeoutOrNull(1_000) { d.await() } == BluetoothGatt.GATT_SUCCESS
    }

    override suspend fun disconnect() {
        stopAdvertising()
        mirror?.cancel()
        mirror = null
        camera?.let { dev -> runCatching { server?.cancelConnection(dev) } }
        camera = null
        runCatching { server?.close() }
        server = null
        _link.value = LinkState.IDLE
    }

    override suspend fun execute(command: CameraCommand): CommandResult = session.execute(command)

    override suspend fun sendGps(fix: GpsFix?): Boolean = session.sendGps(fix)

    override suspend fun wake(target: CameraTarget): CommandResult {
        val suffix = target.serialSuffix ?: return CommandResult.Failed("No se conoce el sufijo de serie de la cámara")
        return wakeAdvertiser.wake(suffix)?.let { CommandResult.Failed(it) } ?: CommandResult.Ok("Baliza emitida durante 20 s")
    }
}
