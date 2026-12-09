package com.example.stopscrolling.permission

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat

/*
 * Reads the permission state of the Bluetooth partner feature (US-26).
 *
 * [isGranted] tells if one permission is granted. In the app it asks Android
 * (see [from]); in the tests it is a simple function, so no phone is needed.
 */
class BluetoothPermissionChecker(
    private val sdkInt: Int,
    private val isGranted: (String) -> Boolean
) {

    /* All the permissions to ask at runtime on this phone, granted or not. */
    fun permissionsToRequest(): List<String> {
        return BluetoothPermissions.permissionsToRequest(sdkInt)
    }

    /* The permissions the user has not granted yet. Empty if there is nothing to ask. */
    fun missingPermissions(): List<String> {
        return permissionsToRequest().filterNot(isGranted)
    }

    /*
     * True if we can use the paired phones: BLUETOOTH_CONNECT is not needed on
     * this Android version, or it is granted.
     */
    @SuppressLint("InlinedApi")
    fun canUseBluetooth(): Boolean {
        if (!BluetoothPermissions.needsConnectPermission(sdkInt)) return true
        return isGranted(Manifest.permission.BLUETOOTH_CONNECT)
    }

    companion object {

        /* The real checker, based on the Android permission system. */
        fun from(context: Context): BluetoothPermissionChecker {
            val appContext = context.applicationContext

            return BluetoothPermissionChecker(
                sdkInt = Build.VERSION.SDK_INT,
                isGranted = { permission ->
                    ContextCompat.checkSelfPermission(appContext, permission) ==
                        PackageManager.PERMISSION_GRANTED
                }
            )
        }
    }
}
