package com.example.stopscrolling.bluetooth

/* A phone that is already paired with this phone in the Android settings. */
data class PairedDevice(
    val name: String,
    val address: String
)

/*
 * What the partner picker needs to know about Bluetooth (US-26).
 * It works like the permission checker of US-04: the real class asks Android,
 * the tests use a fake one.
 */
interface PairedDevicesProvider {

    /* The permission to ask before listing the paired phones, or null if none is needed. */
    fun permissionToRequest(): String?

    /* True if the permission is granted, or not needed on this Android version. */
    fun isPermissionGranted(): Boolean

    /* False if this phone has no Bluetooth. */
    fun hasBluetooth(): Boolean

    /* True if Bluetooth is turned on. */
    fun isBluetoothOn(): Boolean

    /* The paired phones, sorted by name. Empty if the permission is missing. */
    fun pairedDevices(): List<PairedDevice>
}
