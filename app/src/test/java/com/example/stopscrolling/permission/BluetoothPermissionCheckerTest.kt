package com.example.stopscrolling.permission

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BluetoothPermissionCheckerTest {

    private val connect = "android.permission.BLUETOOTH_CONNECT"
    private val notifications = "android.permission.POST_NOTIFICATIONS"

    // A checker for a phone with Android [sdkInt] where only [granted] is granted
    private fun checker(sdkInt: Int, vararg granted: String) =
        BluetoothPermissionChecker(sdkInt) { permission -> permission in granted }

    @Test
    fun `Android 11 can use Bluetooth with nothing granted`() {
        val checker = checker(30)

        assertTrue(checker.canUseBluetooth())
        assertTrue(checker.missingPermissions().isEmpty())
    }

    @Test
    fun `Android 12 cannot use Bluetooth until connect is granted`() {
        assertFalse(checker(31).canUseBluetooth())
        assertEquals(listOf(connect), checker(31).missingPermissions())

        assertTrue(checker(31, connect).canUseBluetooth())
        assertTrue(checker(31, connect).missingPermissions().isEmpty())
    }

    @Test
    fun `Android 13 lists both permissions when nothing is granted`() {
        assertEquals(listOf(connect, notifications), checker(33).missingPermissions())
    }

    @Test
    fun `a missing notification permission does not block Bluetooth`() {
        val checker = checker(33, connect)

        assertTrue(checker.canUseBluetooth())
        assertEquals(listOf(notifications), checker.missingPermissions())
    }

    @Test
    fun `the notification permission alone does not allow Bluetooth`() {
        assertFalse(checker(33, notifications).canUseBluetooth())
    }
}
