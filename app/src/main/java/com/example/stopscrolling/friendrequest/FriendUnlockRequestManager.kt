package com.example.stopscrolling.friendrequest

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withTimeoutOrNull
import java.util.UUID

/**
 * Pure Kotlin coordinator for the requester side of the Bluetooth unlock flow (US-23 / US-25).
 *
 * Responsibilities:
 * - Builds structured [UnlockRequestPayload] instances with unique request IDs.
 * - Enforces a configurable response timeout (default 30 seconds) without hanging.
 * - Handles offline partner, disconnects, and unexpected exceptions safely.
 * - Supports clean retries by issuing a new request ID per attempt.
 * - Guarantees via [consumeApprovalForExtension] that duplicate Approved responses for
 *   the same request ID can never grant more than one +15 minute extension.
 */
class FriendUnlockRequestManager(
    private val transport: FriendUnlockTransport,
    private val timeoutMillis: Long = FriendUnlockConfig.DEFAULT_TIMEOUT_MILLIS,
    private val requestIdGenerator: () -> String = { UUID.randomUUID().toString() },
    private val clock: () -> Long = { System.currentTimeMillis() }
) {
    init {
        require(timeoutMillis > 0L) { "timeoutMillis must be positive, was $timeoutMillis" }
    }

    private val guardLock = Any()
    private val approvedRequestIds = mutableSetOf<String>()
    private val consumedRequestIds = mutableSetOf<String>()

    private val _state = MutableStateFlow<FriendUnlockState>(FriendUnlockState.Idle)
    val state: StateFlow<FriendUnlockState> = _state.asStateFlow()

    /**
     * Sends a new unlock request to [partnerAddress] for [groupName] and awaits a response
     * until [timeoutMillis] expires or the caller cancels the coroutine.
     */
    suspend fun sendRequest(
        partnerAddress: String,
        groupName: String
    ): FriendUnlockState {
        if (partnerAddress.isBlank() || groupName.isBlank()) {
            val errorState = FriendUnlockState.Error(
                error = FriendUnlockError.UNKNOWN,
                details = "Partner address and group name must not be blank"
            )
            _state.value = errorState
            return errorState
        }

        val requestId = requestIdGenerator()
        val payload = UnlockRequestPayload(
            requestId = requestId,
            groupName = groupName,
            extensionMinutes = FriendUnlockConfig.REQUESTED_EXTENSION_MINUTES,
            timestampMillis = clock()
        )

        _state.value = FriendUnlockState.WaitingForResponse(
            requestId = requestId,
            groupName = groupName,
            timeoutMillis = timeoutMillis
        )

        val result = try {
            withTimeoutOrNull(timeoutMillis) {
                transport.sendUnlockRequest(
                    partnerAddress = partnerAddress,
                    payload = payload
                )
            }
        } catch (e: CancellationException) {
            val current = _state.value
            if (current is FriendUnlockState.WaitingForResponse && current.requestId == requestId) {
                _state.value = FriendUnlockState.Idle
            }
            throw e
        } catch (e: Exception) {
            FriendUnlockTransportResult.Failure(
                error = FriendUnlockError.CONNECTION_LOST,
                details = e.message
            )
        }

        val finalState = when (result) {
            null -> FriendUnlockState.Error(error = FriendUnlockError.TIMEOUT)

            is FriendUnlockTransportResult.Failure -> FriendUnlockState.Error(
                error = result.error,
                details = result.details
            )

            is FriendUnlockTransportResult.Response -> handleResponse(
                expectedRequestId = requestId,
                response = result.response
            )
        }

        _state.value = finalState
        return finalState
    }

    /**
     * Atomically marks [requestId] as consumed for the +15 min extension (US-25).
     *
     * Returns true at most once per approved request ID; returns false for unapproved,
     * denied, unknown, or already-consumed request IDs.
     */
    fun consumeApprovalForExtension(requestId: String): Boolean {
        synchronized(guardLock) {
            if (requestId !in approvedRequestIds) {
                return false
            }
            return consumedRequestIds.add(requestId)
        }
    }

    /**
     * Resets the observable state back to [FriendUnlockState.Idle] while retaining the
     * record of already-consumed request IDs so duplicate deliveries stay blocked.
     */
    fun reset() {
        _state.value = FriendUnlockState.Idle
    }

    private fun handleResponse(
        expectedRequestId: String,
        response: UnlockResponse
    ): FriendUnlockState {
        if (response.requestId != expectedRequestId) {
            return FriendUnlockState.Error(
                error = FriendUnlockError.INVALID_RESPONSE,
                details = "Response request ID did not match active request"
            )
        }

        return when (response) {
            is UnlockResponse.Approved -> {
                synchronized(guardLock) {
                    approvedRequestIds.add(response.requestId)
                }
                FriendUnlockState.Approved(requestId = response.requestId)
            }

            is UnlockResponse.Denied -> {
                FriendUnlockState.Denied(requestId = response.requestId)
            }
        }
    }
}