package com.example.stopscrolling.friendrequest

import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class FriendUnlockRequestManagerTest {

    private val partnerAddress = "AA:BB:CC:DD:EE:FF"

    @Test(expected = IllegalArgumentException::class)
    fun nonPositiveTimeout_throwsIllegalArgumentException() {
        FriendUnlockRequestManager(
            transport = FakeFriendUnlockTransport(),
            timeoutMillis = 0L
        )
    }

    @Test
    fun initialState_isIdle() {
        val manager = FriendUnlockRequestManager(transport = FakeFriendUnlockTransport())

        assertEquals(FriendUnlockState.Idle, manager.state.value)
    }

    @Test
    fun approvedResponse_sendsStructuredPayloadAndAllowsSingleExtensionGrant() = runTest {
        val transport = FakeFriendUnlockTransport { _, payload ->
            FriendUnlockTransportResult.Response(UnlockResponse.Approved(payload.requestId))
        }
        val manager = FriendUnlockRequestManager(
            transport = transport,
            requestIdGenerator = { "req-1" },
            clock = { 1_700_000_000_000L }
        )

        val result = manager.sendRequest(partnerAddress, groupName = "Social Media")

        assertEquals(FriendUnlockState.Approved("req-1"), result)
        assertEquals(result, manager.state.value)

        // Verify structured payload matches US-23 requirements.
        assertEquals(1, transport.sentRequests.size)
        val (sentAddress, payload) = transport.sentRequests.first()
        assertEquals(partnerAddress, sentAddress)
        assertEquals("req-1", payload.requestId)
        assertEquals("Social Media", payload.groupName)
        assertEquals(15, payload.extensionMinutes)
        assertEquals(1_700_000_000_000L, payload.timestampMillis)

        // US-25 duplicate-response guard: granted only once per request ID.
        assertTrue(manager.consumeApprovalForExtension("req-1"))
        assertFalse(manager.consumeApprovalForExtension("req-1"))
    }

    @Test
    fun deniedResponse_setsDeniedStateAndRefusesExtensionGrant() = runTest {
        val transport = FakeFriendUnlockTransport { _, payload ->
            FriendUnlockTransportResult.Response(UnlockResponse.Denied(payload.requestId))
        }
        val manager = FriendUnlockRequestManager(
            transport = transport,
            requestIdGenerator = { "req-denied" }
        )

        val result = manager.sendRequest(partnerAddress, groupName = "Games")

        assertEquals(FriendUnlockState.Denied("req-denied"), result)
        assertFalse(manager.consumeApprovalForExtension("req-denied"))
    }

    @Test
    fun duplicateResponseGuard_blocksUnknownIdsAndSurvivesReset() = runTest {
        val transport = FakeFriendUnlockTransport { _, payload ->
            FriendUnlockTransportResult.Response(UnlockResponse.Approved(payload.requestId))
        }
        val manager = FriendUnlockRequestManager(
            transport = transport,
            requestIdGenerator = { "req-42" }
        )

        assertFalse(manager.consumeApprovalForExtension("never-approved"))

        manager.sendRequest(partnerAddress, groupName = "Video")
        assertTrue(manager.consumeApprovalForExtension("req-42"))

        // Even after resetting UI state, replaying the same request ID cannot unlock again.
        manager.reset()
        assertEquals(FriendUnlockState.Idle, manager.state.value)
        assertFalse(manager.consumeApprovalForExtension("req-42"))
    }

    @Test
    fun timeoutExceeded_emitsTimeoutErrorWithoutHanging() = runTest {
        val transport = FakeFriendUnlockTransport { _, payload ->
            // Exceeds the 30-second default timeout (runs instantly under virtual test time).
            delay(FriendUnlockConfig.DEFAULT_TIMEOUT_MILLIS + 5_000L)
            FriendUnlockTransportResult.Response(UnlockResponse.Approved(payload.requestId))
        }
        val manager = FriendUnlockRequestManager(
            transport = transport,
            timeoutMillis = FriendUnlockConfig.DEFAULT_TIMEOUT_MILLIS,
            requestIdGenerator = { "req-timeout" }
        )

        val result = manager.sendRequest(partnerAddress, groupName = "Social")

        assertEquals(FriendUnlockState.Error(FriendUnlockError.TIMEOUT), result)
        assertFalse(manager.consumeApprovalForExtension("req-timeout"))
    }

    @Test
    fun offlinePartnerOrDisconnect_emitsMatchingErrorState() = runTest {
        val offlineTransport = FakeFriendUnlockTransport { _, _ ->
            FriendUnlockTransportResult.Failure(
                error = FriendUnlockError.PARTNER_OFFLINE,
                details = "Remote device unreachable"
            )
        }
        val manager = FriendUnlockRequestManager(transport = offlineTransport)

        val result = manager.sendRequest(partnerAddress, groupName = "Social")

        assertEquals(
            FriendUnlockState.Error(
                error = FriendUnlockError.PARTNER_OFFLINE,
                details = "Remote device unreachable"
            ),
            result
        )
    }

    @Test
    fun unexpectedTransportException_fallsBackToConnectionLostWithoutCrashing() = runTest {
        val throwingTransport = FakeFriendUnlockTransport { _, _ ->
            throw IOException("RFCOMM socket closed")
        }
        val manager = FriendUnlockRequestManager(transport = throwingTransport)

        val result = manager.sendRequest(partnerAddress, groupName = "Social")

        assertEquals(
            FriendUnlockState.Error(
                error = FriendUnlockError.CONNECTION_LOST,
                details = "RFCOMM socket closed"
            ),
            result
        )
    }

    @Test
    fun mismatchedResponseRequestId_isRejectedAndCannotGrantExtension() = runTest {
        val transport = FakeFriendUnlockTransport { _, _ ->
            FriendUnlockTransportResult.Response(UnlockResponse.Approved("stale-other-id"))
        }
        val manager = FriendUnlockRequestManager(
            transport = transport,
            requestIdGenerator = { "req-current" }
        )

        val result = manager.sendRequest(partnerAddress, groupName = "Social")

        assertTrue(result is FriendUnlockState.Error)
        assertEquals(
            FriendUnlockError.INVALID_RESPONSE,
            (result as FriendUnlockState.Error).error
        )
        assertFalse(manager.consumeApprovalForExtension("req-current"))
        assertFalse(manager.consumeApprovalForExtension("stale-other-id"))
    }

    @Test
    fun retryAfterTimeout_issuesFreshRequestIdAndSucceeds() = runTest {
        var attempt = 0
        val transport = FakeFriendUnlockTransport { _, payload ->
            attempt++
            if (attempt == 1) {
                delay(FriendUnlockConfig.DEFAULT_TIMEOUT_MILLIS + 1_000L)
            }
            FriendUnlockTransportResult.Response(UnlockResponse.Approved(payload.requestId))
        }
        var idCounter = 0
        val manager = FriendUnlockRequestManager(
            transport = transport,
            timeoutMillis = FriendUnlockConfig.DEFAULT_TIMEOUT_MILLIS,
            requestIdGenerator = { "req-${++idCounter}" }
        )

        val firstAttempt = manager.sendRequest(partnerAddress, groupName = "Social")
        assertEquals(FriendUnlockState.Error(FriendUnlockError.TIMEOUT), firstAttempt)

        val secondAttempt = manager.sendRequest(partnerAddress, groupName = "Social")
        assertEquals(FriendUnlockState.Approved("req-2"), secondAttempt)
        assertTrue(manager.consumeApprovalForExtension("req-2"))
        assertFalse(manager.consumeApprovalForExtension("req-1"))
    }

    @Test
    fun blankPartnerOrGroupName_returnsUnknownErrorWithoutCallingTransport() = runTest {
        val transport = FakeFriendUnlockTransport()
        val manager = FriendUnlockRequestManager(transport = transport)

        val result = manager.sendRequest(partnerAddress = "   ", groupName = "Social")

        assertTrue(result is FriendUnlockState.Error)
        assertEquals(FriendUnlockError.UNKNOWN, (result as FriendUnlockState.Error).error)
        assertTrue(transport.sentRequests.isEmpty())
    }

    private class FakeFriendUnlockTransport(
        private val handler: suspend (String, UnlockRequestPayload) -> FriendUnlockTransportResult = { _, payload ->
            FriendUnlockTransportResult.Response(UnlockResponse.Approved(payload.requestId))
        }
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
}