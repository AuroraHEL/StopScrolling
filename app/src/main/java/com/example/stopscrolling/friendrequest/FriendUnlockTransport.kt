package com.example.stopscrolling.friendrequest

/**
 * Result returned by [FriendUnlockTransport] for a single unlock request attempt.
 */
sealed interface FriendUnlockTransportResult {
    data class Response(val response: UnlockResponse) : FriendUnlockTransportResult
    data class Failure(
        val error: FriendUnlockError,
        val details: String? = null
    ) : FriendUnlockTransportResult
}

/**
 * Transport boundary for sending an unlock request to a paired partner and awaiting
 * their Approve/Deny response.
 *
 * Once US-26 merges, an RFCOMM adapter implements this interface on top of the
 * Classic Bluetooth connection manager.
 */
interface FriendUnlockTransport {
    suspend fun sendUnlockRequest(
        partnerAddress: String,
        payload: UnlockRequestPayload
    ): FriendUnlockTransportResult
}