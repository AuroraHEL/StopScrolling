package com.example.stopscrolling.friendrequest

/**
 * Shared configuration constants for remote friend unlock requests (US-23 / US-25).
 */
object FriendUnlockConfig {
    const val DEFAULT_TIMEOUT_MILLIS: Long = 30_000L
    const val REQUESTED_EXTENSION_MINUTES: Int = 15
}

/**
 * Structured unlock request sent to the paired accountability partner (US-23).
 */
data class UnlockRequestPayload(
    val requestId: String,
    val groupName: String,
    val extensionMinutes: Int = FriendUnlockConfig.REQUESTED_EXTENSION_MINUTES,
    val timestampMillis: Long
)

/**
 * Decision returned by the paired accountability partner (US-24 / US-25).
 */
sealed interface UnlockResponse {
    val requestId: String

    data class Approved(override val requestId: String) : UnlockResponse
    data class Denied(override val requestId: String) : UnlockResponse
}

/**
 * Categorized failure reasons when sending a remote unlock request (US-23).
 */
enum class FriendUnlockError {
    TIMEOUT,
    PARTNER_OFFLINE,
    CONNECTION_LOST,
    BLUETOOTH_OFF,
    PERMISSION_DENIED,
    INVALID_RESPONSE,
    UNKNOWN
}

/**
 * Lifecycle state of an active remote unlock request on the requester's phone (US-23 / US-25).
 */
sealed interface FriendUnlockState {

    /** No request is currently active. */
    data object Idle : FriendUnlockState

    /** Request has been sent and the phone is waiting for the partner's decision. */
    data class WaitingForResponse(
        val requestId: String,
        val groupName: String,
        val timeoutMillis: Long
    ) : FriendUnlockState

    /** Partner approved the request; eligible for a single +15 min extension. */
    data class Approved(
        val requestId: String
    ) : FriendUnlockState

    /** Partner declined the request; overlay stays active so other challenges remain available. */
    data class Denied(
        val requestId: String
    ) : FriendUnlockState

    /** Request failed due to timeout, disconnect, offline partner, or Bluetooth state. */
    data class Error(
        val error: FriendUnlockError,
        val details: String? = null
    ) : FriendUnlockState
}