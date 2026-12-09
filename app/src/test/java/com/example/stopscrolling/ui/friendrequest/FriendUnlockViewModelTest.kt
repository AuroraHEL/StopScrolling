package com.example.stopscrolling.ui.friendrequest

import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import com.example.stopscrolling.R
import com.example.stopscrolling.friendrequest.FriendUnlockConfig
import com.example.stopscrolling.friendrequest.FriendUnlockError
import com.example.stopscrolling.friendrequest.FriendUnlockRequestManager
import com.example.stopscrolling.friendrequest.FriendUnlockState
import com.example.stopscrolling.friendrequest.FriendUnlockTransport
import com.example.stopscrolling.friendrequest.FriendUnlockTransportResult
import com.example.stopscrolling.friendrequest.UnlockRequestPayload
import com.example.stopscrolling.friendrequest.UnlockResponse
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class FriendUnlockViewModelTest {

    private val testDispatcher = StandardTestDispatcher()
    private val partnerName = "Adeline's Pixel"
    private val partnerAddress = "AA:BB:CC:DD:EE:FF"
    private val groupName = "Social Media"

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun teardown() {
        Dispatchers.resetMain()
    }

    @Test
    fun startRequest_transitionsFromWaitingToApprovedAndConsumesApprovalOnce() = runTest(testDispatcher) {
        val deferred = CompletableDeferred<FriendUnlockTransportResult>()
        val manager = FriendUnlockRequestManager(
            transport = object : FriendUnlockTransport {
                override suspend fun sendUnlockRequest(
                    partnerAddress: String,
                    payload: UnlockRequestPayload
                ): FriendUnlockTransportResult = deferred.await()
            },
            requestIdGenerator = { "req-1" }
        )
        val viewModel = FriendUnlockViewModel(
            requestManager = manager,
            partnerName = partnerName,
            partnerAddress = partnerAddress,
            groupName = groupName
        )

        viewModel.startRequest()
        runCurrent()

        assertEquals(FriendUnlockUiStatus.Waiting, viewModel.uiState.value.status)
        assertFalse(viewModel.consumeApprovalIfNeeded())

        deferred.complete(FriendUnlockTransportResult.Response(UnlockResponse.Approved("req-1")))
        advanceUntilIdle()

        assertEquals(FriendUnlockUiStatus.Approved("req-1"), viewModel.uiState.value.status)
        assertTrue(viewModel.consumeApprovalIfNeeded())
        assertFalse(viewModel.consumeApprovalIfNeeded())
    }

    @Test
    fun startRequest_whileAlreadyWaiting_ignoresDuplicateCall() = runTest(testDispatcher) {
        val deferred = CompletableDeferred<FriendUnlockTransportResult>()
        var sendCount = 0
        val manager = FriendUnlockRequestManager(
            transport = object : FriendUnlockTransport {
                override suspend fun sendUnlockRequest(
                    partnerAddress: String,
                    payload: UnlockRequestPayload
                ): FriendUnlockTransportResult {
                    sendCount++
                    return deferred.await()
                }
            }
        )
        val viewModel = FriendUnlockViewModel(
            requestManager = manager,
            partnerName = partnerName,
            partnerAddress = partnerAddress,
            groupName = groupName
        )

        viewModel.startRequest()
        runCurrent()
        viewModel.startRequest()
        runCurrent()

        assertEquals(1, sendCount)
        deferred.complete(FriendUnlockTransportResult.Response(UnlockResponse.Denied("ignored")))
        advanceUntilIdle()
    }

    @Test
    fun deniedResponse_setsDeniedStatusAndRefusesExtensionConsumption() = runTest(testDispatcher) {
        val manager = FriendUnlockRequestManager(
            transport = object : FriendUnlockTransport {
                override suspend fun sendUnlockRequest(
                    partnerAddress: String,
                    payload: UnlockRequestPayload
                ): FriendUnlockTransportResult {
                    return FriendUnlockTransportResult.Response(UnlockResponse.Denied(payload.requestId))
                }
            },
            requestIdGenerator = { "req-denied" }
        )
        val viewModel = FriendUnlockViewModel(
            requestManager = manager,
            partnerName = partnerName,
            partnerAddress = partnerAddress,
            groupName = groupName
        )

        viewModel.startRequest()
        advanceUntilIdle()

        assertEquals(FriendUnlockUiStatus.Denied, viewModel.uiState.value.status)
        assertFalse(viewModel.consumeApprovalIfNeeded())
    }

    @Test
    fun retryRequest_afterErrorSucceedsWithNewRequestId() = runTest(testDispatcher) {
        var attempt = 0
        var idCounter = 0
        val manager = FriendUnlockRequestManager(
            transport = object : FriendUnlockTransport {
                override suspend fun sendUnlockRequest(
                    partnerAddress: String,
                    payload: UnlockRequestPayload
                ): FriendUnlockTransportResult {
                    attempt++
                    return if (attempt == 1) {
                        FriendUnlockTransportResult.Failure(FriendUnlockError.PARTNER_OFFLINE)
                    } else {
                        FriendUnlockTransportResult.Response(UnlockResponse.Approved(payload.requestId))
                    }
                }
            },
            requestIdGenerator = { "req-${++idCounter}" }
        )
        val viewModel = FriendUnlockViewModel(
            requestManager = manager,
            partnerName = partnerName,
            partnerAddress = partnerAddress,
            groupName = groupName
        )

        viewModel.startRequest()
        advanceUntilIdle()
        assertEquals(
            FriendUnlockUiStatus.Error(FriendUnlockError.PARTNER_OFFLINE),
            viewModel.uiState.value.status
        )

        viewModel.retryRequest()
        advanceUntilIdle()
        assertEquals(FriendUnlockUiStatus.Approved("req-2"), viewModel.uiState.value.status)
        assertTrue(viewModel.consumeApprovalIfNeeded())
        assertFalse(viewModel.consumeApprovalIfNeeded())
    }

    @Test
    fun cancelRequest_cancelsActiveRequestAndResetsToIdle() = runTest(testDispatcher) {
        val deferred = CompletableDeferred<FriendUnlockTransportResult>()
        var transportCancelled = false
        val manager = FriendUnlockRequestManager(
            transport = object : FriendUnlockTransport {
                override suspend fun sendUnlockRequest(
                    partnerAddress: String,
                    payload: UnlockRequestPayload
                ): FriendUnlockTransportResult {
                    return try {
                        deferred.await()
                    } catch (e: CancellationException) {
                        transportCancelled = true
                        throw e
                    }
                }
            }
        )
        val viewModel = FriendUnlockViewModel(
            requestManager = manager,
            partnerName = partnerName,
            partnerAddress = partnerAddress,
            groupName = groupName
        )

        viewModel.startRequest()
        runCurrent()
        assertEquals(FriendUnlockUiStatus.Waiting, viewModel.uiState.value.status)

        viewModel.cancelRequest()
        advanceUntilIdle()

        assertTrue(transportCancelled)
        assertEquals(FriendUnlockUiStatus.Idle, viewModel.uiState.value.status)
        assertEquals(FriendUnlockState.Idle, manager.state.value)
    }

    @Test
    fun onCleared_viaFactoryAndViewModelStore_cancelsActiveRequestAndResetsManager() = runTest(testDispatcher) {
        val deferred = CompletableDeferred<FriendUnlockTransportResult>()
        var transportCancelled = false
        val manager = FriendUnlockRequestManager(
            transport = object : FriendUnlockTransport {
                override suspend fun sendUnlockRequest(
                    partnerAddress: String,
                    payload: UnlockRequestPayload
                ): FriendUnlockTransportResult {
                    return try {
                        deferred.await()
                    } catch (e: CancellationException) {
                        transportCancelled = true
                        throw e
                    }
                }
            }
        )
        val store = ViewModelStore()
        val factory = FriendUnlockViewModel.factory(
            requestManager = manager,
            partnerName = partnerName,
            partnerAddress = partnerAddress,
            groupName = groupName
        )
        val viewModel = ViewModelProvider(store, factory)[FriendUnlockViewModel::class.java]

        viewModel.startRequest()
        runCurrent()
        assertEquals(FriendUnlockUiStatus.Waiting, viewModel.uiState.value.status)

        store.clear()
        advanceUntilIdle()

        assertTrue(transportCancelled)
        assertEquals(FriendUnlockState.Idle, manager.state.value)
    }

    @Test
    fun toUiState_mapsAllFriendUnlockStatesAccurately() {
        val expectedMinutes = FriendUnlockConfig.REQUESTED_EXTENSION_MINUTES

        val idle = FriendUnlockState.Idle.toUiState(partnerName, groupName)
        assertEquals(FriendUnlockUiStatus.Idle, idle.status)
        assertEquals(partnerName, idle.partnerName)
        assertEquals(groupName, idle.groupName)
        assertEquals(expectedMinutes, idle.extensionMinutes)

        val waiting = FriendUnlockState.WaitingForResponse("req-1", groupName, 30_000L)
            .toUiState(partnerName, groupName)
        assertEquals(FriendUnlockUiStatus.Waiting, waiting.status)
        assertEquals(expectedMinutes, waiting.extensionMinutes)

        val approved = FriendUnlockState.Approved("req-1")
            .toUiState(partnerName, groupName)
        assertEquals(FriendUnlockUiStatus.Approved("req-1"), approved.status)
        assertEquals(expectedMinutes, approved.extensionMinutes)

        val denied = FriendUnlockState.Denied("req-1")
            .toUiState(partnerName, groupName)
        assertEquals(FriendUnlockUiStatus.Denied, denied.status)
        assertEquals(expectedMinutes, denied.extensionMinutes)

        val error = FriendUnlockState.Error(FriendUnlockError.BLUETOOTH_OFF, details = "raw error")
            .toUiState(partnerName, groupName)
        assertEquals(FriendUnlockUiStatus.Error(FriendUnlockError.BLUETOOTH_OFF), error.status)
        assertEquals(expectedMinutes, error.extensionMinutes)
    }

    @Test
    fun messageRes_mapsEveryFriendUnlockErrorToDistinctMessage() {
        val expectedMappings = mapOf(
            FriendUnlockError.TIMEOUT to R.string.friend_unlock_error_timeout,
            FriendUnlockError.PARTNER_OFFLINE to R.string.friend_unlock_error_partner_offline,
            FriendUnlockError.CONNECTION_LOST to R.string.friend_unlock_error_connection_lost,
            FriendUnlockError.BLUETOOTH_OFF to R.string.friend_unlock_error_bluetooth_off,
            FriendUnlockError.PERMISSION_DENIED to R.string.friend_unlock_error_permission_denied,
            FriendUnlockError.INVALID_RESPONSE to R.string.friend_unlock_error_invalid_response,
            FriendUnlockError.UNKNOWN to R.string.friend_unlock_error_unknown
        )

        assertEquals(FriendUnlockError.entries.toSet(), expectedMappings.keys)

        val resolvedResources = FriendUnlockError.entries.map { error ->
            val resId = error.messageRes()
            assertNotEquals(0, resId)
            assertEquals(expectedMappings.getValue(error), resId)
            resId
        }
        assertEquals(FriendUnlockError.entries.size, resolvedResources.toSet().size)
    }
}