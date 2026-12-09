package com.example.stopscrolling.ui.approval

import com.example.stopscrolling.friendrequest.FakeUnlockResponseChannel
import com.example.stopscrolling.friendrequest.IncomingUnlockRequestRepository
import com.example.stopscrolling.friendrequest.UnlockMessageCodec
import com.example.stopscrolling.friendrequest.UnlockRequestPayload
import com.example.stopscrolling.friendrequest.UnlockResponse
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** US-24: the states of the approval screen and the answers of the user. */
@OptIn(ExperimentalCoroutinesApi::class)
class ApprovalViewModelTest {

    private val testDispatcher = StandardTestDispatcher()
    private var now = 1_000_000L
    private val repository = IncomingUnlockRequestRepository(
        clock = { now },
        expiryMillis = 30_000L
    )

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun teardown() {
        Dispatchers.resetMain()
    }

    private fun receive(
        id: String = "req-1",
        requesterName: String? = "Aurora's phone",
        channel: FakeUnlockResponseChannel = FakeUnlockResponseChannel()
    ): FakeUnlockResponseChannel {
        val line = UnlockMessageCodec.encodeRequest(
            UnlockRequestPayload(id, "Social Media", 15, 5L)
        )
        repository.receive(line, requesterName, channel)
        return channel
    }

    private fun viewModel(requestId: String? = "req-1") = ApprovalViewModel(repository, requestId)

    // ---------- Showing the request ----------

    @Test
    fun aWaitingRequest_isShownWithItsDetailsAndTheTimeLeft() {
        receive()

        val state = viewModel().uiState.value

        assertEquals(
            ApprovalUiState.Pending(
                requesterName = "Aurora's phone",
                groupName = "Social Media",
                extensionMinutes = 15,
                remainingSeconds = 30
            ),
            state
        )
    }

    @Test
    fun aRequestFromAnUnknownPhone_hasNoName() {
        receive(requesterName = null)

        val state = viewModel().uiState.value as ApprovalUiState.Pending

        assertEquals(null, state.requesterName)
    }

    @Test
    fun withoutARequestId_theRequestIsNotFound() {
        receive()

        assertEquals(ApprovalUiState.NotFound, viewModel(requestId = null).uiState.value)
    }

    @Test
    fun anUnknownRequest_isNotFound() {
        receive()

        assertEquals(ApprovalUiState.NotFound, viewModel("other").uiState.value)
    }

    @Test
    fun aRequestThatExpiredBeforeTheScreenOpened_isNotFound() {
        receive()
        now += 30_000L

        assertEquals(ApprovalUiState.NotFound, viewModel().uiState.value)
    }

    // ---------- Time left ----------

    @Test
    fun refresh_updatesTheTimeLeft_roundedUp() {
        receive()
        val viewModel = viewModel()

        now += 12_400L
        viewModel.refresh()

        assertEquals(18, (viewModel.uiState.value as ApprovalUiState.Pending).remainingSeconds)

        now += 17_000L // 600 ms left
        viewModel.refresh()

        assertEquals(1, (viewModel.uiState.value as ApprovalUiState.Pending).remainingSeconds)
    }

    @Test
    fun refresh_whenTheRequestExpiresWhileShown_becomesExpired() {
        receive()
        val viewModel = viewModel()

        now += 30_000L
        viewModel.refresh()

        assertEquals(ApprovalUiState.Expired, viewModel.uiState.value)
    }

    @Test
    fun refresh_doesNothingAfterTheEnd() = runTest(testDispatcher) {
        receive()
        val viewModel = viewModel()
        viewModel.approve()
        advanceUntilIdle()

        now += 100_000L
        viewModel.refresh()

        assertEquals(ApprovalUiState.Done(approved = true), viewModel.uiState.value)
    }

    // ---------- Answering ----------

    @Test
    fun approve_sendsApproved_andShowsTheResult() = runTest(testDispatcher) {
        val channel = receive()
        val viewModel = viewModel()

        viewModel.approve()
        advanceUntilIdle()

        assertEquals(ApprovalUiState.Done(approved = true), viewModel.uiState.value)
        assertEquals(1, channel.sentLines.size)
        assertEquals(UnlockResponse.Approved("req-1"), UnlockMessageCodec.parseResponse(channel.sentLines[0]))
    }

    @Test
    fun deny_sendsDenied_andShowsTheResult() = runTest(testDispatcher) {
        val channel = receive()
        val viewModel = viewModel()

        viewModel.deny()
        advanceUntilIdle()

        assertEquals(ApprovalUiState.Done(approved = false), viewModel.uiState.value)
        assertEquals(UnlockResponse.Denied("req-1"), UnlockMessageCodec.parseResponse(channel.sentLines[0]))
    }

    @Test
    fun whileTheAnswerIsSent_theScreenShowsItIsSending() = runTest(testDispatcher) {
        receive()
        val viewModel = viewModel()

        viewModel.approve()

        // The answer is not sent yet: the coroutine did not run
        assertTrue((viewModel.uiState.value as ApprovalUiState.Pending).isSending)

        advanceUntilIdle()
        assertEquals(ApprovalUiState.Done(approved = true), viewModel.uiState.value)
    }

    @Test
    fun aSecondTap_sendsNothingMore() = runTest(testDispatcher) {
        val channel = receive()
        val viewModel = viewModel()

        viewModel.approve()
        viewModel.deny()
        viewModel.approve()
        advanceUntilIdle()
        viewModel.deny()
        advanceUntilIdle()

        assertEquals(1, channel.sentLines.size)
        assertEquals(ApprovalUiState.Done(approved = true), viewModel.uiState.value)
    }

    @Test
    fun whenTheAnswerCannotBeSent_theScreenSaysSo() = runTest(testDispatcher) {
        receive(channel = FakeUnlockResponseChannel(sendResult = false))
        val viewModel = viewModel()

        viewModel.approve()
        advanceUntilIdle()

        assertEquals(ApprovalUiState.SendFailed, viewModel.uiState.value)
    }

    @Test
    fun answeringAfterTheExpiry_isExpired_andNothingIsSent() = runTest(testDispatcher) {
        val channel = receive()
        val viewModel = viewModel()

        // The screen did not refresh yet, but the time is over
        now += 30_000L
        viewModel.approve()
        advanceUntilIdle()

        assertEquals(ApprovalUiState.Expired, viewModel.uiState.value)
        assertTrue(channel.sentLines.isEmpty())
    }

    @Test
    fun tapsOnANotFoundRequest_doNothing() = runTest(testDispatcher) {
        val channel = receive()
        val viewModel = viewModel("other")

        viewModel.approve()
        viewModel.deny()
        advanceUntilIdle()

        assertEquals(ApprovalUiState.NotFound, viewModel.uiState.value)
        assertTrue(channel.sentLines.isEmpty())
    }

    @Test
    fun theRequestAnsweredFromAnotherScreen_isNotFoundForTheSecondOne() = runTest(testDispatcher) {
        val channel = receive()
        val first = viewModel()
        val second = viewModel()

        first.approve()
        advanceUntilIdle()
        second.deny()
        advanceUntilIdle()

        // The second screen finds nothing to answer when it asks the repository
        assertEquals(1, channel.sentLines.size)
        assertEquals(ApprovalUiState.NotFound, second.uiState.value)
    }
}
