package com.example.stopscrolling.friendrequest

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** US-24: the requests that wait for the answer of the user, and the answers that are sent. */
class IncomingUnlockRequestRepositoryTest {

    private var now = 1_000_000L

    private fun repository(
        expiryMillis: Long = 30_000L,
        maxPending: Int = 5
    ) = IncomingUnlockRequestRepository(
        clock = { now },
        expiryMillis = expiryMillis,
        maxPending = maxPending
    )

    private fun line(id: String = "req-1", group: String = "Social Media") =
        UnlockMessageCodec.encodeRequest(
            UnlockRequestPayload(
                requestId = id,
                groupName = group,
                extensionMinutes = 15,
                timestampMillis = 123L
            )
        )

    // ---------- Receiving ----------

    @Test
    fun receive_validRequest_isKeptAndTheConnectionStaysOpen() {
        val repository = repository()
        val channel = FakeUnlockResponseChannel()

        val result = repository.receive(line(), "Aurora's phone", channel)

        assertTrue(result is ReceiveResult.Accepted)
        val request = (result as ReceiveResult.Accepted).request
        assertEquals("req-1", request.payload.requestId)
        assertEquals("Social Media", request.payload.groupName)
        assertEquals("Aurora's phone", request.requesterName)
        assertEquals(now, request.receivedAtMillis)
        assertEquals(listOf(request), repository.requests.value)
        assertFalse(channel.closed)
    }

    @Test
    fun receive_invalidLine_isRefusedAndTheConnectionIsClosedWithoutAnAnswer() {
        val repository = repository()
        val channel = FakeUnlockResponseChannel()

        val result = repository.receive("this is not a request", "Phone", channel)

        assertEquals(ReceiveResult.Invalid, result)
        assertTrue(channel.closed)
        assertTrue(channel.sentLines.isEmpty())
        assertTrue(repository.requests.value.isEmpty())
    }

    @Test
    fun receive_blankRequesterName_becomesUnknown() {
        val repository = repository()

        val result = repository.receive(line(), "   ", FakeUnlockResponseChannel())

        assertNull((result as ReceiveResult.Accepted).request.requesterName)
    }

    @Test
    fun receive_sameIdWhileWaiting_isADuplicate_andTheNewConnectionIsClosed() {
        val repository = repository()
        val first = FakeUnlockResponseChannel()
        val second = FakeUnlockResponseChannel()

        repository.receive(line("same"), "Phone", first)
        val result = repository.receive(line("same"), "Phone", second)

        assertEquals(ReceiveResult.Duplicate, result)
        assertTrue(second.closed)
        assertFalse(first.closed)
        assertEquals(1, repository.requests.value.size)
    }

    @Test
    fun receive_sameIdAfterTheAnswer_isNotShownAgain() = runBlocking {
        val repository = repository()
        repository.receive(line("old"), "Phone", FakeUnlockResponseChannel())
        repository.decide("old", approve = true)

        val replay = FakeUnlockResponseChannel()
        val result = repository.receive(line("old"), "Phone", replay)

        assertEquals(ReceiveResult.Duplicate, result)
        assertTrue(replay.closed)
        assertTrue(repository.requests.value.isEmpty())
    }

    @Test
    fun receive_tooManyWaitingRequests_isRefused() {
        val repository = repository(maxPending = 2)
        repository.receive(line("a"), null, FakeUnlockResponseChannel())
        repository.receive(line("b"), null, FakeUnlockResponseChannel())

        val extra = FakeUnlockResponseChannel()
        val result = repository.receive(line("c"), null, extra)

        assertEquals(ReceiveResult.TooManyPending, result)
        assertTrue(extra.closed)
        assertEquals(listOf("a", "b"), repository.requests.value.map { it.payload.requestId })
    }

    @Test
    fun receive_afterOldRequestsExpired_makesRoomForNewOnes() {
        val repository = repository(expiryMillis = 30_000L, maxPending = 1)
        val old = FakeUnlockResponseChannel()
        repository.receive(line("old"), null, old)

        now += 30_000L
        val result = repository.receive(line("new"), null, FakeUnlockResponseChannel())

        assertTrue(result is ReceiveResult.Accepted)
        assertTrue(old.closed)
        assertEquals(listOf("new"), repository.requests.value.map { it.payload.requestId })
    }

    @Test
    fun requests_areOrderedFromTheOldestToTheNewest() {
        val repository = repository()

        repository.receive(line("first"), null, FakeUnlockResponseChannel())
        now += 1_000
        repository.receive(line("second"), null, FakeUnlockResponseChannel())

        assertEquals(listOf("first", "second"), repository.requests.value.map { it.payload.requestId })
    }

    // ---------- Finding and time left ----------

    @Test
    fun find_returnsTheWaitingRequest_orNull() {
        val repository = repository()
        repository.receive(line("req-1"), "Phone", FakeUnlockResponseChannel())

        assertEquals("req-1", repository.find("req-1")?.payload?.requestId)
        assertNull(repository.find("unknown"))
    }

    @Test
    fun find_afterTheExpiry_returnsNull_andClosesTheConnection() {
        val repository = repository(expiryMillis = 30_000L)
        val channel = FakeUnlockResponseChannel()
        repository.receive(line(), "Phone", channel)

        now += 29_999L
        assertEquals("req-1", repository.find("req-1")?.payload?.requestId)
        assertFalse(channel.closed)

        now += 1L
        assertNull(repository.find("req-1"))
        assertTrue(channel.closed)
        assertTrue(repository.requests.value.isEmpty())
    }

    @Test
    fun remainingMillis_countsDownToZero() {
        val repository = repository(expiryMillis = 30_000L)
        val request = (repository.receive(line(), null, FakeUnlockResponseChannel())
            as ReceiveResult.Accepted).request

        assertEquals(30_000L, repository.remainingMillis(request))
        now += 12_000L
        assertEquals(18_000L, repository.remainingMillis(request))
        now += 100_000L
        assertEquals(0L, repository.remainingMillis(request))
    }

    // ---------- Answering ----------

    @Test
    fun approve_sendsAnApprovedResponseWithTheSameId() = runBlocking {
        val repository = repository()
        val channel = FakeUnlockResponseChannel()
        repository.receive(line("req-7"), "Phone", channel)

        val result = repository.decide("req-7", approve = true)

        assertEquals(DecisionResult.Sent(approved = true), result)
        assertEquals(1, channel.sentLines.size)
        assertEquals(UnlockResponse.Approved("req-7"), UnlockMessageCodec.parseResponse(channel.sentLines[0]))
        assertTrue(repository.requests.value.isEmpty())
    }

    @Test
    fun deny_sendsADeniedResponseWithTheSameId() = runBlocking {
        val repository = repository()
        val channel = FakeUnlockResponseChannel()
        repository.receive(line("req-8"), "Phone", channel)

        val result = repository.decide("req-8", approve = false)

        assertEquals(DecisionResult.Sent(approved = false), result)
        assertEquals(UnlockResponse.Denied("req-8"), UnlockMessageCodec.parseResponse(channel.sentLines[0]))
    }

    @Test
    fun decide_unknownRequest_isNotFound_andNothingIsSent() = runBlocking {
        val repository = repository()
        val channel = FakeUnlockResponseChannel()
        repository.receive(line("req-1"), "Phone", channel)

        val result = repository.decide("other", approve = true)

        assertEquals(DecisionResult.NotFound, result)
        assertTrue(channel.sentLines.isEmpty())
        assertEquals(1, repository.requests.value.size)
    }

    @Test
    fun decide_twice_sendsOnlyOneAnswer() = runBlocking {
        val repository = repository()
        val channel = FakeUnlockResponseChannel()
        repository.receive(line(), "Phone", channel)

        val first = repository.decide("req-1", approve = true)
        val second = repository.decide("req-1", approve = false)

        assertEquals(DecisionResult.Sent(approved = true), first)
        assertEquals(DecisionResult.NotFound, second)
        assertEquals(1, channel.sentLines.size)
    }

    @Test
    fun decide_whileTheAnswerIsBeingSent_anotherTapIsNotFound() = runBlocking {
        val repository = repository()
        var secondResult: DecisionResult? = null
        val channel = FakeUnlockResponseChannel()
        // The user taps Deny at the very moment the Approve answer is on its way
        channel.onSend = {
            secondResult = runBlocking { repository.decide("req-1", approve = false) }
        }
        repository.receive(line(), "Phone", channel)

        val first = repository.decide("req-1", approve = true)

        assertEquals(DecisionResult.Sent(approved = true), first)
        assertEquals(DecisionResult.NotFound, secondResult)
        assertEquals(1, channel.sentLines.size)
    }

    @Test
    fun decide_afterTheExpiry_isExpired_nothingIsSent_andTheConnectionIsClosed() = runBlocking {
        val repository = repository(expiryMillis = 30_000L)
        val channel = FakeUnlockResponseChannel()
        repository.receive(line(), "Phone", channel)

        now += 30_000L
        val result = repository.decide("req-1", approve = true)

        assertEquals(DecisionResult.Expired, result)
        assertTrue(channel.sentLines.isEmpty())
        assertTrue(channel.closed)
        assertTrue(repository.requests.value.isEmpty())
    }

    @Test
    fun decide_justBeforeTheExpiry_stillSendsTheAnswer() = runBlocking {
        val repository = repository(expiryMillis = 30_000L)
        val channel = FakeUnlockResponseChannel()
        repository.receive(line(), "Phone", channel)

        now += 29_999L
        val result = repository.decide("req-1", approve = true)

        assertEquals(DecisionResult.Sent(approved = true), result)
    }

    @Test
    fun decide_whenTheAnswerCannotBeSent_isSendFailed_andTheRequestIsGone() = runBlocking {
        val repository = repository()
        val channel = FakeUnlockResponseChannel(sendResult = false)
        repository.receive(line(), "Phone", channel)

        val result = repository.decide("req-1", approve = true)

        assertEquals(DecisionResult.SendFailed, result)
        assertTrue(repository.requests.value.isEmpty())
        // It cannot come back by itself
        assertNull(repository.find("req-1"))
    }

    @Test
    fun answeringOneRequest_doesNotTouchTheOthers() = runBlocking {
        val repository = repository()
        val first = FakeUnlockResponseChannel()
        val second = FakeUnlockResponseChannel()
        repository.receive(line("a"), null, first)
        repository.receive(line("b"), null, second)

        repository.decide("a", approve = true)

        assertEquals(listOf("b"), repository.requests.value.map { it.payload.requestId })
        assertEquals(1, first.sentLines.size)
        assertTrue(second.sentLines.isEmpty())
        assertFalse(second.closed)
    }

    // ---------- Giving up ----------

    @Test
    fun discard_removesTheRequest_andClosesItsConnectionWithoutAnAnswer() = runBlocking {
        val repository = repository()
        val channel = FakeUnlockResponseChannel()
        val other = FakeUnlockResponseChannel()
        repository.receive(line("a"), null, channel)
        repository.receive(line("b"), null, other)

        repository.discard("a")

        assertTrue(channel.closed)
        assertTrue(channel.sentLines.isEmpty())
        assertFalse(other.closed)
        assertEquals(listOf("b"), repository.requests.value.map { it.payload.requestId })
        assertNull(repository.find("a"))
        assertEquals(DecisionResult.NotFound, repository.decide("a", approve = true))
    }

    @Test
    fun discard_ofAnUnknownRequest_doesNothing() {
        val repository = repository()
        val channel = FakeUnlockResponseChannel()
        repository.receive(line("a"), null, channel)

        repository.discard("unknown")

        assertFalse(channel.closed)
        assertEquals(1, repository.requests.value.size)
    }

    @Test
    fun discard_doesNotAllowTheSameIdAgain() {
        val repository = repository()
        repository.receive(line("a"), null, FakeUnlockResponseChannel())
        repository.discard("a")

        val result = repository.receive(line("a"), null, FakeUnlockResponseChannel())

        assertEquals(ReceiveResult.Duplicate, result)
    }

    // ---------- Closing ----------

    @Test
    fun closeAll_closesEveryConnectionWithoutAnAnswer() = runBlocking {
        val repository = repository()
        val first = FakeUnlockResponseChannel()
        val second = FakeUnlockResponseChannel()
        repository.receive(line("a"), null, first)
        repository.receive(line("b"), null, second)

        repository.closeAll()

        assertTrue(first.closed && second.closed)
        assertTrue(first.sentLines.isEmpty() && second.sentLines.isEmpty())
        assertTrue(repository.requests.value.isEmpty())
        assertEquals(DecisionResult.NotFound, repository.decide("a", approve = true))
    }
}
