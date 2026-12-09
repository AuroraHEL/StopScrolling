package com.example.stopscrolling.permission

import android.Manifest
import android.annotation.SuppressLint
import android.os.Build

/*
 * Which permissions the Bluetooth partner feature needs (US-26).
 *
 * It works like [ChallengePermissions] (US-04): one place knows the rules for
 * every Android version, so the screens never look at the version themselves.
 *
 * - Android 11 (API 30) and lower: BLUETOOTH is a normal permission.
 *   It is only in the manifest, nothing is asked at runtime.
 * - Android 12 (API 31) and higher: BLUETOOTH_CONNECT is asked at runtime.
 *   We need it to list the paired phones, to listen and to connect.
 * - Android 13 (API 33) and higher: POST_NOTIFICATIONS is asked at runtime.
 *   The partner phone shows a notification for each request (US-24).
 * - Android 14 (API 34) and higher: FOREGROUND_SERVICE_CONNECTED_DEVICE is a
 *   normal permission. It is only in the manifest.
 *
 * We never scan for devices, so we do not need BLUETOOTH_SCAN or the location.
 */
object BluetoothPermissions {

    // The constants are copied into our code when the app is built, so they are safe
    // on old phones. We only ask for a permission on the versions that know it.
    @SuppressLint("InlinedApi")
    val runtimeRequirements: List<PermissionRequirement> = listOf(
        PermissionRequirement(
            permission = Manifest.permission.BLUETOOTH_CONNECT,
            minSdk = Build.VERSION_CODES.S
        ),
        PermissionRequirement(
            permission = Manifest.permission.POST_NOTIFICATIONS,
            minSdk = Build.VERSION_CODES.TIRAMISU
        )
    )

    /* The permissions to ask at runtime on a phone with Android [sdkInt]. */
    fun permissionsToRequest(sdkInt: Int): List<String> {
        return runtimeRequirements
            .filter { sdkInt >= it.minSdk }
            .map { it.permission }
    }

    /*
     * True if BLUETOOTH_CONNECT must be granted before we can use the paired phones.
     * The notification permission is not needed for this: only the partner phone
     * shows notifications.
     */
    fun needsConnectPermission(sdkInt: Int): Boolean {
        return sdkInt >= Build.VERSION_CODES.S
    }
}
