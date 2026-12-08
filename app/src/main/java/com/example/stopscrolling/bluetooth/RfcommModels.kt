package com.example.stopscrolling.bluetooth

import java.io.Closeable
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream

/** Why a request over Bluetooth failed. The names match the errors of the unlock request (US-23). */
enum class RfcommError {
    TIMEOUT,
    PARTNER_OFFLINE,
    CONNECTION_LOST,
    BLUETOOTH_OFF,
    PERMISSION_DENIED,
    INVALID_RESPONSE,
    UNKNOWN
}

/** The result of sending one request and waiting for the answer. */
sealed interface RfcommResult {

    /** The partner answered with one line of text. */
    data class Response(val line: String) : RfcommResult

    /** Nothing was answered. [error] says why. */
    data class Failure(
        val error: RfcommError,
        val details: String? = null
    ) : RfcommResult
}

/** A problem that we can name. [error] says which one. */
class RfcommException(
    val error: RfcommError,
    message: String? = null
) : IOException(message)

/** The other phone sent a line that is too long to be a message. */
class InvalidLineException(message: String) : IOException(message)

/** An open connection with the other phone. */
interface RfcommConnection : Closeable {

    /** The Bluetooth address of the other phone. It is used to check who is talking to us. */
    val remoteAddress: String

    val input: InputStream
    val output: OutputStream
}

/** Opens a connection to a paired phone (the phone that asks). */
interface RfcommConnector {
    suspend fun connect(address: String): RfcommConnection
}

/** Waits for connections from other phones (the partner phone). */
interface RfcommListener : Closeable {

    /** Waits until a phone connects. It throws an IOException when the listener is closed. */
    fun accept(): RfcommConnection
}
