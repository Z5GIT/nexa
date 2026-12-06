package ir.nexa.messenger.transport

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build

object NearbyPermissions {
    /** Runtime permissions required by the Bluetooth + Wi-Fi Direct discovery paths. */
    fun requiredRuntimePermissions(includeBluetoothAdvertise: Boolean = false): Array<String> {
        val permissions = mutableListOf<String>()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            permissions += Manifest.permission.BLUETOOTH_SCAN
            permissions += Manifest.permission.BLUETOOTH_CONNECT
            if (includeBluetoothAdvertise) permissions += Manifest.permission.BLUETOOTH_ADVERTISE
        } else {
            // Legacy Bluetooth discovery needs location permission on Android 11 and older.
            permissions += Manifest.permission.ACCESS_FINE_LOCATION
            permissions += Manifest.permission.ACCESS_COARSE_LOCATION
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            permissions += Manifest.permission.NEARBY_WIFI_DEVICES
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            // Wi-Fi Direct discovery on Android 12 also needs fine location.
            permissions += Manifest.permission.ACCESS_FINE_LOCATION
            permissions += Manifest.permission.ACCESS_COARSE_LOCATION
        }
        return permissions.distinct().toTypedArray()
    }

    fun missingRuntimePermissions(
        context: Context,
        includeBluetoothAdvertise: Boolean = false
    ): List<String> = requiredRuntimePermissions(includeBluetoothAdvertise).filter { permission ->
            context.checkSelfPermission(permission) != PackageManager.PERMISSION_GRANTED
        }
}
