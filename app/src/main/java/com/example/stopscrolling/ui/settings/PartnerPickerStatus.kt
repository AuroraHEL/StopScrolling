package com.example.stopscrolling.ui.settings

import com.example.stopscrolling.permission.PermissionStatus

/* What the partner section of the settings can show (US-26). */
enum class PartnerPickerStatus {
    /* This phone has no Bluetooth. */
    NOT_SUPPORTED,

    /* The Bluetooth permission is missing, so we cannot list the paired phones. */
    PERMISSION_MISSING,

    /* Bluetooth is turned off. */
    BLUETOOTH_OFF,

    /* Everything works, but no phone is paired yet. */
    NO_PAIRED_DEVICES,

    /* The list of paired phones can be shown. */
    READY
}

/* The rules that decide the [PartnerPickerStatus]. Pure code, easy to test. */
object PartnerPickerRules {

    /*
     * The first problem that stops the user wins, because it must be solved first:
     * no Bluetooth, then the permission, then Bluetooth turned off, then no paired phone.
     */
    fun statusOf(
        hasBluetooth: Boolean,
        permission: PermissionStatus,
        bluetoothOn: Boolean,
        pairedCount: Int
    ): PartnerPickerStatus = when {
        !hasBluetooth -> PartnerPickerStatus.NOT_SUPPORTED
        permission != PermissionStatus.NOT_NEEDED &&
            permission != PermissionStatus.GRANTED -> PartnerPickerStatus.PERMISSION_MISSING
        !bluetoothOn -> PartnerPickerStatus.BLUETOOTH_OFF
        pairedCount == 0 -> PartnerPickerStatus.NO_PAIRED_DEVICES
        else -> PartnerPickerStatus.READY
    }
}
