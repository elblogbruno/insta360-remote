package dev.i360remote.bluetooth

import android.annotation.SuppressLint
import android.bluetooth.le.AdvertiseCallback
import android.bluetooth.le.AdvertiseData
import android.bluetooth.le.AdvertiseSettings
import android.content.Context
import dev.i360remote.domain.ConnectionDiagnostics
import dev.i360remote.domain.LogKind
import dev.i360remote.protocol.RemoteProtocol
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Wake-on-BLE: anuncia la baliza "ORBIT" con el sufijo de serie de la cámara. La cámara apagada
 * con "Bluetooth Wake-up" activado la escanea y se enciende (X3: ESP32; X5: probado con CoreBluetooth).
 */
class WakeAdvertiser(private val context: Context, private val diagnostics: ConnectionDiagnostics) {

    fun beaconData(serialSuffix: String): AdvertiseData = AdvertiseData.Builder()
        .addManufacturerData(RemoteProtocol.APPLE_COMPANY_ID, RemoteProtocol.wakeManufacturerData(serialSuffix))
        .setIncludeDeviceName(false)
        .setIncludeTxPowerLevel(false)
        .build()

    /** Anuncio legacy conectable a ~100 ms: el escáner con ciclo de trabajo de la cámara no ve intervalos lentos. */
    val settings: AdvertiseSettings = AdvertiseSettings.Builder()
        .setAdvertiseMode(AdvertiseSettings.ADVERTISE_MODE_LOW_LATENCY)
        .setTxPowerLevel(AdvertiseSettings.ADVERTISE_TX_POWER_HIGH)
        .setConnectable(true)
        .setTimeout(0)
        .build()

    /** Anuncia durante [durationMs] y para. Devuelve null si arrancó bien, o el motivo del fallo. */
    @SuppressLint("MissingPermission")
    suspend fun wake(serialSuffix: String, durationMs: Long = 20_000): String? {
        val adv = BleSupport.adapter(context)?.bluetoothLeAdvertiser
            ?: return "Este dispositivo no puede anunciar BLE (modo periférico no soportado)"
        val started = CompletableDeferred<Int>()
        val cb = object : AdvertiseCallback() {
            override fun onStartSuccess(settingsInEffect: AdvertiseSettings) { started.complete(0) }
            override fun onStartFailure(errorCode: Int) { started.complete(errorCode) }
        }
        val data = beaconData(serialSuffix)
        diagnostics.log(LogKind.TX, "adv", "Baliza Wake-on-BLE para $serialSuffix", RemoteProtocol.wakeManufacturerData(serialSuffix))
        adv.startAdvertising(settings, data, cb)
        val code = withTimeoutOrNull(3_000) { started.await() } ?: -1
        if (code != 0) {
            runCatching { adv.stopAdvertising(cb) }
            return "No se pudo anunciar la baliza (código $code)"
        }
        try {
            delay(durationMs)
        } finally {
            runCatching { adv.stopAdvertising(cb) }
            diagnostics.log(LogKind.EVENT, "adv", "Baliza detenida")
        }
        return null
    }
}
