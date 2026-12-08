package com.example.stopscrolling.friendrequest

import com.example.stopscrolling.bluetooth.IncomingRequest
import com.example.stopscrolling.data.TrustedPartner
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope

/**
 * Receives each request that the Bluetooth server gives to the partner phone (US-24).
 *
 * Only the trusted partner of US-26 can ask: the Bluetooth address of the phone that connected
 * must be the saved address of the partner. Any other phone, or no partner at all, is refused.
 * For a valid request from the partner, the request is kept in [repository] and [onAccepted]
 * is called (the service shows the notification there). If [onAccepted] returns false (the user
 * cannot see the request, for example because the notifications are off), the request is
 * discarded at once, so the requester does not wait for the timeout.
 *
 * Whatever is refused, the connection is closed and nothing is answered. It never throws,
 * so a broken message or a storage problem cannot crash the service.
 *
 * [scope] runs the closing of the connections in the background.
 */
class IncomingRequestHandler(
    private val repository: IncomingUnlockRequestRepository,
    private val trustedPartner: suspend () -> TrustedPartner?,
    private val scope: CoroutineScope,
    private val onAccepted: (PendingUnlockRequest) -> Boolean
) {

    /* Returns true if the request is kept and waits for the answer of the user. */
    suspend fun handle(incoming: IncomingRequest): Boolean {
        return try {
            val partner = trustedPartner()

            if (partner == null || !partner.address.equals(incoming.remoteAddress, ignoreCase = true)) {
                incoming.close()
                return false
            }

            val result = repository.receive(
                line = incoming.line,
                // The name that the user chose is better than the name that the phone says
                requesterName = partner.name,
                channel = RfcommUnlockResponseChannel(incoming, scope)
            )

            if (result !is ReceiveResult.Accepted) return false

            val shown = try {
                onAccepted(result.request)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Nobody can tell the user about this request, so nobody can answer it
                repository.discard(result.request.payload.requestId)
                return false
            }

            if (!shown) {
                // Nobody can tell the user about this request, so nobody can answer it
                repository.discard(result.request.payload.requestId)
                return false
            }

            true
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // The partner could not be read, or the notification failed: give up on this request
            try {
                incoming.close()
            } catch (_: Exception) {
                // Nothing more to do
            }
            false
        }
    }
}
