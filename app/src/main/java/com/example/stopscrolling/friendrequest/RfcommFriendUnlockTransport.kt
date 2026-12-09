package com.example.stopscrolling.friendrequest

import com.example.stopscrolling.bluetooth.RfcommClient
import com.example.stopscrolling.bluetooth.RfcommConfig
import com.example.stopscrolling.bluetooth.RfcommError
import com.example.stopscrolling.bluetooth.RfcommResult

/**
 * Adapts [RfcommClient] (US-26) and [UnlockMessageCodec] (US-24) to [FriendUnlockTransport]
 * for the requester side of the Bluetooth unlock flow (US-23 / US-25).
 */
class RfcommFriendUnlockTransport(
    private val client: RfcommClient,
    private val timeoutMillis: Long = RfcommConfig.DEFAULT_RESPONSE_TIMEOUT_MILLIS
) : FriendUnlockTransport {

    override suspend fun sendUnlockRequest(
        partnerAddress: String,
        payload: UnlockRequestPayload
    ): FriendUnlockTransportResult {
        val encodedRequest = UnlockMessageCodec.encodeRequest(payload)
        return when (val result = client.request(partnerAddress, encodedRequest, timeoutMillis)) {
            is RfcommResult.Failure -> FriendUnlockTransportResult.Failure(
                error = result.error.toFriendUnlockError(),
                details = result.details
            )

            is RfcommResult.Response -> {
                val parsed = UnlockMessageCodec.parseResponse(result.line)
                if (parsed != null) {
                    FriendUnlockTransportResult.Response(parsed)
                } else {
                    FriendUnlockTransportResult.Failure(
                        error = FriendUnlockError.INVALID_RESPONSE,
                        details = "Could not parse unlock response"
                    )
                }
            }
        }
    }
}

internal fun RfcommError.toFriendUnlockError(): FriendUnlockError = when (this) {
    RfcommError.TIMEOUT -> FriendUnlockError.TIMEOUT
    RfcommError.PARTNER_OFFLINE -> FriendUnlockError.PARTNER_OFFLINE
    RfcommError.CONNECTION_LOST -> FriendUnlockError.CONNECTION_LOST
    RfcommError.BLUETOOTH_OFF -> FriendUnlockError.BLUETOOTH_OFF
    RfcommError.PERMISSION_DENIED -> FriendUnlockError.PERMISSION_DENIED
    RfcommError.INVALID_RESPONSE -> FriendUnlockError.INVALID_RESPONSE
    RfcommError.UNKNOWN -> FriendUnlockError.UNKNOWN
}