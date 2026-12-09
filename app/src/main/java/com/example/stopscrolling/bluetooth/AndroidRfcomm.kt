// The Bluetooth permission is checked in requireBluetoothReady() before any call that needs it
@file:SuppressLint("MissingPermission")

package com.example.stopscrolling.bluetooth

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothServerSocket
import android.bluetooth.BluetoothSocket
import android.content.Context
import com.example.stopscrolling.permission.BluetoothPermissionChecker
import java.io.Closeable
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream

/*
 * The real Bluetooth code of US-26. It is a thin layer on top of the Android classes.
 * The logic is in RfcommClient and RfcommServer, which the unit tests cover with fake
 * connections. This file needs two real phones to be tested.
 */

/** The Bluetooth adapter of this phone, or null if the phone has no Bluetooth. */
internal fun adapterOf(context: Context): BluetoothAdapter? {
    val manager = context.applicationContext.getSystemService(BluetoothManager::class.java)
    return manager?.adapter
}

/** Throws a [RfcommException] if Bluetooth cannot be used right now. */
private fun requireBluetoothReady(
    adapter: BluetoothAdapter?,
    permissions: BluetoothPermissionChecker
): BluetoothAdapter {
    if (adapter == null) {
        throw RfcommException(RfcommError.BLUETOOTH_OFF, "This phone has no Bluetooth")
    }
    if (!permissions.canUseBluetooth()) {
        throw RfcommException(RfcommError.PERMISSION_DENIED, "The Bluetooth permission is missing")
    }
    if (!adapter.isEnabled) {
        throw RfcommException(RfcommError.BLUETOOTH_OFF, "Bluetooth is turned off")
    }
    return adapter
}

private fun closeQuietly(closeable: Closeable) {
    try {
        closeable.close()
    } catch (_: IOException) {
        // Nothing to do: we wanted to close it anyway
    }
}

/** Opens connections to a paired phone with Classic Bluetooth (RFCOMM). */
class AndroidRfcommConnector(
    private val adapter: BluetoothAdapter?,
    private val permissions: BluetoothPermissionChecker
) : RfcommConnector {

    override suspend fun connect(address: String): RfcommConnection {
        val readyAdapter = requireBluetoothReady(adapter, permissions)

        val socket: BluetoothSocket = try {
            readyAdapter.getRemoteDevice(address)
                .createRfcommSocketToServiceRecord(RfcommConfig.SERVICE_UUID)
        } catch (_: IllegalArgumentException) {
            throw RfcommException(RfcommError.UNKNOWN, "The Bluetooth address is not valid")
        }

        try {
            // connect() waits until the partner answers. If we are canceled, we close the socket.
            blockingCancellable(onCancel = { closeQuietly(socket) }) {
                socket.connect()
            }
        } catch (e: Exception) {
            // Canceled, partner not reachable or permission lost: nothing stays open
            closeQuietly(socket)
            throw e
        }

        return AndroidRfcommConnection(socket)
    }

    companion object {
        fun from(context: Context): AndroidRfcommConnector {
            return AndroidRfcommConnector(
                adapter = adapterOf(context),
                permissions = BluetoothPermissionChecker.from(context)
            )
        }
    }
}

/** Opens the server socket of the partner phone. Give [open] to [RfcommServer]. */
class AndroidRfcommListenerFactory(
    private val adapter: BluetoothAdapter?,
    private val permissions: BluetoothPermissionChecker
) {

    fun open(): RfcommListener {
        val readyAdapter = requireBluetoothReady(adapter, permissions)

        // "Secure" socket: Android asks for the pairing if the phones are not paired
        val serverSocket = readyAdapter.listenUsingRfcommWithServiceRecord(
            RfcommConfig.SERVICE_NAME,
            RfcommConfig.SERVICE_UUID
        )
        return AndroidRfcommListener(serverSocket)
    }

    companion object {
        fun from(context: Context): AndroidRfcommListenerFactory {
            return AndroidRfcommListenerFactory(
                adapter = adapterOf(context),
                permissions = BluetoothPermissionChecker.from(context)
            )
        }
    }
}

private class AndroidRfcommConnection(
    private val socket: BluetoothSocket
) : RfcommConnection {

    override val remoteAddress: String get() = socket.remoteDevice.address
    override val input: InputStream get() = socket.inputStream
    override val output: OutputStream get() = socket.outputStream

    override fun close() = closeQuietly(socket)
}

private class AndroidRfcommListener(
    private val serverSocket: BluetoothServerSocket
) : RfcommListener {

    override fun accept(): RfcommConnection = AndroidRfcommConnection(serverSocket.accept())

    override fun close() = closeQuietly(serverSocket)
}
