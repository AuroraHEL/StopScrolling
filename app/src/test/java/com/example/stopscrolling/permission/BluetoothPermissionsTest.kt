package com.example.stopscrolling.permission

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BluetoothPermissionsTest {

    private val connect = "android.permission.BLUETOOTH_CONNECT"
    private val notifications = "android.permission.POST_NOTIFICATIONS"

    @Test
    fun `Android 11 and lower ask nothing at runtime`() {
        // BLUETOOTH is a normal permission: it is only in the manifest
        assertEquals(emptyList<String>(), BluetoothPermissions.permissionsToRequest(30))
        assertEquals(emptyList<String>(), BluetoothPermissions.permissionsToRequest(24))
    }

    @Test
    fun `Android 12 asks only the connect permission`() {
        assertEquals(listOf(connect), BluetoothPermissions.permissionsToRequest(31))
        assertEquals(listOf(connect), BluetoothPermissions.permissionsToRequest(32))
    }

    @Test
    fun `Android 13 also asks the notification permission`() {
        assertEquals(
            listOf(connect, notifications),
            BluetoothPermissions.permissionsToRequest(33)
        )
    }

    @Test
    fun `Android 14 and later ask the same as Android 13`() {
        // FOREGROUND_SERVICE_CONNECTED_DEVICE is a normal permission: manifest only
        assertEquals(
            listOf(connect, notifications),
            BluetoothPermissions.permissionsToRequest(34)
        )
        assertEquals(
            listOf(connect, notifications),
            BluetoothPermissions.permissionsToRequest(37)
        )
    }

    @Test
    fun `the connect permission is needed from Android 12`() {
        assertFalse(BluetoothPermissions.needsConnectPermission(30))
        assertTrue(BluetoothPermissions.needsConnectPermission(31))
        assertTrue(BluetoothPermissions.needsConnectPermission(34))
    }
}
