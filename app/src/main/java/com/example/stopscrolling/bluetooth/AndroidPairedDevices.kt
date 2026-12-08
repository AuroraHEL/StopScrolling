// The Bluetooth permission is checked in pairedDevices() before the call that needs it
@file:SuppressLint("MissingPermission")

package com.example.stopscrolling.bluetooth

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.content.Context
import android.os.Build
import com.example.stopscrolling.permission.BluetoothPermissionChecker
import com.example.stopscrolling.permission.BluetoothPermissions

/*
 * The real [PairedDevicesProvider]: a thin layer on top of the Android Bluetooth classes.
 * The rules are in the permission classes and in the view model, which have unit tests.
 */
class AndroidPairedDevices(
    private val adapter: BluetoothAdapter?,
    private val permissions: BluetoothPermissionChecker,
    private val sdkInt: Int
) : PairedDevicesProvider {

    @SuppressLint("InlinedApi")
    override fun permissionToRequest(): String? {
        return if (BluetoothPermissions.needsConnectPermission(sdkInt)) {
            Manifest.permission.BLUETOOTH_CONNECT
        } else {
            null
        }
    }

    override fun isPermissionGranted(): Boolean = permissions.canUseBluetooth()

    override fun hasBluetooth(): Boolean = adapter != null

    override fun isBluetoothOn(): Boolean = adapter?.isEnabled == true

    override fun pairedDevices(): List<PairedDevice> {
        if (adapter == null || !permissions.canUseBluetooth()) return emptyList()

        return try {
            adapter.bondedDevices
                .orEmpty()
                .map { device ->
                    PairedDevice(
                        // A phone can have no name or an empty name: show the address instead
                        name = device.name?.takeIf { it.isNotBlank() } ?: device.address,
                        address = device.address
                    )
                }
                .sortedBy { it.name.lowercase() }
        } catch (_: SecurityException) {
            // The permission was revoked just now
            emptyList()
        }
    }

    companion object {
        fun from(context: Context): AndroidPairedDevices {
            return AndroidPairedDevices(
                adapter = adapterOf(context),
                permissions = BluetoothPermissionChecker.from(context),
                sdkInt = Build.VERSION.SDK_INT
            )
        }
    }
}
