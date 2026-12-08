package dev.i360remote.bluetooth

import android.annotation.SuppressLint
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.os.ParcelUuid
import dev.i360remote.protocol.BleUuids
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

data class ScannedCamera(val address: String, val name: String, val rssi: Int, val advertisesBe80: Boolean)

/** Descubre cámaras Insta360 por nombre ("X3 7KCMTK"), servicio BE80 o fabricante Arashi Vision (0x1A2B). */
class CameraScanner(private val context: Context) {
    @SuppressLint("MissingPermission")
    fun scan(): Flow<ScannedCamera> = callbackFlow {
        val scanner = BleSupport.adapter(context)?.bluetoothLeScanner
            ?: throw IllegalStateException("Bluetooth desactivado o no disponible")
        val cb = object : ScanCallback() {
            override fun onScanResult(callbackType: Int, result: ScanResult) {
                val rec = result.scanRecord
                val name = rec?.deviceName ?: result.device.name ?: return
                val be80 = rec?.serviceUuids?.contains(ParcelUuid(BleUuids.DIRECT_SERVICE)) == true
                val arashi = rec?.getManufacturerSpecificData(ARASHI_VISION_ID) != null
                if (be80 || arashi || isInsta360Name(name)) {
                    trySend(ScannedCamera(result.device.address, name, result.rssi, be80))
                }
            }

            override fun onScanFailed(errorCode: Int) {
                close(IllegalStateException("Escaneo BLE fallido (código $errorCode)"))
            }
        }
        val settings = ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build()
        scanner.startScan(null, settings, cb)
        awaitClose { runCatching { scanner.stopScan(cb) } }
    }

    companion object {
        const val ARASHI_VISION_ID = 0x1A2B
        private val NAME = Regex("""^(X3|X4|X5|ONE X2|ONE X3|ONE RS|ONE R|ONE X) [0-9A-Z]{6}$""")
        fun isInsta360Name(name: String) = NAME.matches(name)
    }
}
