package com.example.stopscrolling.ui.settings

import com.example.stopscrolling.permission.PermissionStatus
import org.junit.Assert.assertEquals
import org.junit.Test

class PartnerPickerRulesTest {

    @Test
    fun `a phone without Bluetooth cannot choose a partner`() {
        // Even if everything else is wrong too, this is the first thing to say
        val status = PartnerPickerRules.statusOf(
            hasBluetooth = false,
            permission = PermissionStatus.NOT_GRANTED,
            bluetoothOn = false,
            pairedCount = 0
        )

        assertEquals(PartnerPickerStatus.NOT_SUPPORTED, status)
    }

    @Test
    fun `a missing permission comes before Bluetooth turned off`() {
        val missing = listOf(
            PermissionStatus.NOT_GRANTED,
            PermissionStatus.DENIED,
            PermissionStatus.DENIED_PERMANENTLY
        )

        missing.forEach { permission ->
            val status = PartnerPickerRules.statusOf(
                hasBluetooth = true,
                permission = permission,
                bluetoothOn = false,
                pairedCount = 0
            )

            assertEquals(PartnerPickerStatus.PERMISSION_MISSING, status)
        }
    }

    @Test
    fun `Bluetooth turned off is reported when the permission is granted`() {
        val status = PartnerPickerRules.statusOf(
            hasBluetooth = true,
            permission = PermissionStatus.GRANTED,
            bluetoothOn = false,
            pairedCount = 3
        )

        assertEquals(PartnerPickerStatus.BLUETOOTH_OFF, status)
    }

    @Test
    fun `no paired phone is reported when everything else works`() {
        val status = PartnerPickerRules.statusOf(
            hasBluetooth = true,
            permission = PermissionStatus.GRANTED,
            bluetoothOn = true,
            pairedCount = 0
        )

        assertEquals(PartnerPickerStatus.NO_PAIRED_DEVICES, status)
    }

    @Test
    fun `the list is ready when there is a paired phone`() {
        val status = PartnerPickerRules.statusOf(
            hasBluetooth = true,
            permission = PermissionStatus.GRANTED,
            bluetoothOn = true,
            pairedCount = 2
        )

        assertEquals(PartnerPickerStatus.READY, status)
    }

    @Test
    fun `an old Android version needs no permission`() {
        val status = PartnerPickerRules.statusOf(
            hasBluetooth = true,
            permission = PermissionStatus.NOT_NEEDED,
            bluetoothOn = true,
            pairedCount = 1
        )

        assertEquals(PartnerPickerStatus.READY, status)
    }
}
