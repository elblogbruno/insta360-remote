package dev.i360remote.bluetooth

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat

/** Capacidades BLE del dispositivo que ejecuta la app (teléfono o reloj). */
data class BleSupport(
    val bleAvailable: Boolean,
    val enabled: Boolean,
    /** Puede anunciar: necesario para Wake-on-BLE y para emular el mando. */
    val advertising: Boolean,
    /** Varios anuncios simultáneos (baliza + anuncio de emparejamiento). */
    val multipleAdvertising: Boolean,
    val missingPermissions: List<String>,
) {
    val peripheralMode: Boolean get() = advertising

    companion object {
        fun adapter(context: Context): BluetoothAdapter? =
            context.getSystemService(BluetoothManager::class.java)?.adapter

        fun requiredPermissions(): List<String> = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            listOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.BLUETOOTH_ADVERTISE)
        } else {
            listOf(Manifest.permission.ACCESS_FINE_LOCATION)
        }

        fun of(context: Context): BleSupport {
            val a = adapter(context)
            val missing = requiredPermissions().filter {
                ContextCompat.checkSelfPermission(context, it) != PackageManager.PERMISSION_GRANTED
            }
            val ble = a != null && context.packageManager.hasSystemFeature(PackageManager.FEATURE_BLUETOOTH_LE)
            val on = a?.isEnabled == true
            return BleSupport(
                bleAvailable = ble,
                enabled = on,
                advertising = ble && on && runCatching { a!!.bluetoothLeAdvertiser != null }.getOrDefault(false),
                multipleAdvertising = ble && on && a!!.isMultipleAdvertisementSupported,
                missingPermissions = missing,
            )
        }
    }
}
