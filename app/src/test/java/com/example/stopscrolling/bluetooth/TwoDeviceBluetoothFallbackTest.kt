package com.example.stopscrolling.bluetooth

import com.example.stopscrolling.friendrequest.FriendUnlockError
import com.example.stopscrolling.friendrequest.FriendUnlockRequestManager
import com.example.stopscrolling.friendrequest.FriendUnlockState
import com.example.stopscrolling.friendrequest.FriendUnlockTransport
import com.example.stopscrolling.friendrequest.FriendUnlockTransportResult
import com.example.stopscrolling.friendrequest.UnlockRequestPayload
import com.example.stopscrolling.friendrequest.UnlockResponse
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Unit and integration tests for Bluetooth fallback scenarios, protocol edge cases,
 * and error handling (PC-04 / US-23, US-24, US-25, US-26).
 */
class TwoDeviceBluetoothFallbackTest {

    private val partnerAddress = "AA:BB:CC:DD:EE:FF"

    private class TestFriendUnlockTransport(
        private val handler: suspend (String, UnlockRequestPayload) -> FriendUnlockTransportResult
    ) : FriendUnlockTransport {
        val sentRequests = mutableListOf<Pair<String, UnlockRequestPayload>>()

        override suspend fun sendUnlockRequest(
            partnerAddress: String,
            payload: UnlockRequestPayload
        ): FriendUnlockTransportResult {
            sentRequests.add(partnerAddress to payload)
            return handler(partnerAddress, payload)
        }
    }

    @Test
    fun bluetoothDisabled_returnsBluetoothOffErrorState() = runTest {
        val transport = TestFriendUnlockTransport { _, _ ->
            FriendUnlockTransportResult.Failure(
                error = FriendUnlockError.BLUETOOTH_OFF,
                details = "Bluetooth adapter is turned off"
            )
        }
        val manager = FriendUnlockRequestManager(transport = transport)

        val result = manager.sendRequest(partnerAddress, groupName = "Social")

        assertEquals(
            FriendUnlockState.Error(
                error = FriendUnlockError.BLUETOOTH_OFF,
                details = "Bluetooth adapter is turned off"
            ),
            result
        )
        assertFalse(manager.consumeApprovalForExtension("req-1"))
    }

    @Test
    fun missingBluetoothPermission_returnsPermissionDeniedErrorState() = runTest {
        val transport = TestFriendUnlockTransport { _, _ ->
            FriendUnlockTransportResult.Failure(
                error = FriendUnlockError.PERMISSION_DENIED,
                details = "BLUETOOTH_CONNECT permission missing"
            )
        }
        val manager = FriendUnlockRequestManager(transport = transport)

        val result = manager.sendRequest(partnerAddress, groupName = "Social")

        assertEquals(
            FriendUnlockState.Error(
                error = FriendUnlockError.PERMISSION_DENIED,
                details = "BLUETOOTH_CONNECT permission missing"
            ),
            result
        )
    }

    @Test
    fun partnerUnresponsive_timesOutAndEmitsTimeoutError() = runTest {
        val transport = TestFriendUnlockTransport { _, payload ->
            delay(2_000L) // Exceeds test timeout
            FriendUnlockTransportResult.Response(UnlockResponse.Approved(payload.requestId))
        }
        val manager = FriendUnlockRequestManager(
            transport = transport,
            timeoutMillis = 500L,
            requestIdGenerator = { "req-timeout" }
        )

        val result = manager.sendRequest(partnerAddress, groupName = "Social")

        assertEquals(FriendUnlockState.Error(FriendUnlockError.TIMEOUT), result)
        assertFalse(manager.consumeApprovalForExtension("req-timeout"))
    }

    @Test
    fun malformedResponseLine_returnsInvalidResponseError() = runTest {
        val transport = TestFriendUnlockTransport { _, _ ->
            FriendUnlockTransportResult.Failure(
                error = FriendUnlockError.INVALID_RESPONSE,
                details = "Could not parse JSON response line"
            )
        }
        val manager = FriendUnlockRequestManager(transport = transport)

        val result = manager.sendRequest(partnerAddress, groupName = "Social")

        assertEquals(
            FriendUnlockState.Error(
                error = FriendUnlockError.INVALID_RESPONSE,
                details = "Could not parse JSON response line"
            ),
            result
        )
    }

    @Test
    fun cancelWhileWaiting_resetsStateToIdle() = runTest {
        val transport = TestFriendUnlockTransport { _, _ ->
            delay(10_000L)
            FriendUnlockTransportResult.Failure(FriendUnlockError.TIMEOUT)
        }
        val manager = FriendUnlockRequestManager(
            transport = transport,
            timeoutMillis = 10_000L,
            requestIdGenerator = { "req-cancel" }
        )

        val job = launch {
            manager.sendRequest(partnerAddress, groupName = "Social")
        }

        delay(100L)
        assertTrue(manager.state.value is FriendUnlockState.WaitingForResponse)

        // The manager must go back to Idle by itself when the caller cancels (for example when
        // the user closes the overlay). cancelAndJoin waits until the cancellation is handled.
        job.cancelAndJoin()

        assertEquals(FriendUnlockState.Idle, manager.state.value)
        assertFalse(manager.consumeApprovalForExtension("req-cancel"))
    }

    @Test
    fun duplicateResponseDelivery_preventsMultipleExtensions() = runTest {
        val transport = TestFriendUnlockTransport { _, payload ->
            FriendUnlockTransportResult.Response(UnlockResponse.Approved(payload.requestId))
        }
        val manager = FriendUnlockRequestManager(
            transport = transport,
            requestIdGenerator = { "req-dup-test" }
        )

        val result = manager.sendRequest(partnerAddress, groupName = "Social")
        assertEquals(FriendUnlockState.Approved("req-dup-test"), result)

        // First consumption succeeds
        assertTrue(manager.consumeApprovalForExtension("req-dup-test"))

        // Duplicate consumption attempts fail
        assertFalse(manager.consumeApprovalForExtension("req-dup-test"))
        assertFalse(manager.consumeApprovalForExtension("req-dup-test"))
    }
}
