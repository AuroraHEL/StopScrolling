package com.example.stopscrolling.friendrequest

import com.example.stopscrolling.bluetooth.IncomingRequest
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * Answers a request through its open Bluetooth connection (US-24).
 * It is the link between the Bluetooth server and [IncomingUnlockRequestRepository].
 *
 * [scope] runs the closing of the connection in the background: closing a Bluetooth
 * connection can take time, and [UnlockResponseChannel.close] must not wait for it.
 */
class RfcommUnlockResponseChannel(
    private val incoming: IncomingRequest,
    private val scope: CoroutineScope
) : UnlockResponseChannel {

    /* Sends the line and closes the connection. Returns false if the phone is not there anymore. */
    override suspend fun send(line: String): Boolean = incoming.respond(line)

    override fun close() {
        scope.launch { incoming.close() }
    }
}
