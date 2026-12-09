package com.example.stopscrolling.friendrequest

import com.example.stopscrolling.bluetooth.FakeConnection
import com.example.stopscrolling.bluetooth.IncomingRequest
import com.example.stopscrolling.data.TrustedPartner
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** US-24: what happens to each message that arrives on the partner phone. */
class IncomingRequestHandlerTest {

    private val partnerAddress = "AA:BB:CC:DD:EE:FF"
    private var partner: TrustedPartner? = TrustedPartner("Aurora", partnerAddress)

    private val job = Job()
    private val scope = CoroutineScope(job + Dispatchers.Unconfined)

    private val repository = IncomingUnlockRequestRepository(clock = { 1_000L })
    private val accepted = mutableListOf<PendingUnlockRequest>()
    private val handler = IncomingRequestHandler(
        repository = repository,
        trustedPartner = { partner },
        scope = scope,
        onAccepted = { accepted.add(it) }
    )

    private fun requestLine(id: String = "req-1") = UnlockMessageCodec.encodeRequest(
        UnlockRequestPayload(id, "Social Media", 15, 7L)
    )

    private fun connection(address: String = partnerAddress) = FakeConnection(remoteAddress = address)

    // Some closings run in the background: wait for them before looking at the result
    private suspend fun waitForBackgroundWork() {
        job.children.forEach { it.join() }
    }

    @Test
    fun aValidRequestFromThePartner_isKept_withTheNameOfThePartner() = runBlocking {
        val connection = connection()

        val kept = handler.handle(IncomingRequest(requestLine(), connection))
        waitForBackgroundWork()

        assertTrue(kept)
        assertEquals(1, accepted.size)
        assertEquals("req-1", accepted[0].payload.requestId)
        assertEquals("Aurora", accepted[0].requesterName)
        assertEquals(listOf(accepted[0]), repository.requests.value)
        // The connection stays open until the user answers
        assertFalse(connection.closed)
    }

    @Test
    fun theAddressIsComparedWithoutCaseDifferences() = runBlocking {
        val kept = handler.handle(IncomingRequest(requestLine(), connection(partnerAddress.lowercase())))

        assertTrue(kept)
    }

    @Test
    fun aRequestFromAnotherPhone_isRefused_andTheConnectionIsClosed() = runBlocking {
        val stranger = connection("11:22:33:44:55:66")

        val kept = handler.handle(IncomingRequest(requestLine(), stranger))

        assertFalse(kept)
        assertTrue(accepted.isEmpty())
        assertTrue(repository.requests.value.isEmpty())
        assertTrue(stranger.closed)
    }

    @Test
    fun withoutATrustedPartner_everyRequestIsRefused() = runBlocking {
        partner = null
        val connection = connection()

        val kept = handler.handle(IncomingRequest(requestLine(), connection))

        assertFalse(kept)
        assertTrue(accepted.isEmpty())
        assertTrue(connection.closed)
    }

    @Test
    fun theTrustedPartnerIsReadAgainForEachRequest() = runBlocking {
        val first = handler.handle(IncomingRequest(requestLine("a"), connection()))

        // The user chooses another partner in the Settings
        partner = TrustedPartner("Someone else", "11:22:33:44:55:66")
        val second = handler.handle(IncomingRequest(requestLine("b"), connection()))

        assertTrue(first)
        assertFalse(second)
        assertEquals(listOf("a"), accepted.map { it.payload.requestId })
    }

    @Test
    fun aMessageThatIsNotARequest_isDropped_withoutAnswerOrNotification() = runBlocking {
        val connection = connection()

        val kept = handler.handle(IncomingRequest("hello, I am not a request", connection))
        waitForBackgroundWork()

        assertFalse(kept)
        assertTrue(accepted.isEmpty())
        assertTrue(repository.requests.value.isEmpty())
        assertTrue(connection.closed)
    }

    @Test
    fun aResponseSentByMistake_isDropped() = runBlocking {
        val response = UnlockMessageCodec.encodeResponse(UnlockResponse.Approved("req-1"))
        val connection = connection()

        val kept = handler.handle(IncomingRequest(response, connection))
        waitForBackgroundWork()

        assertFalse(kept)
        assertTrue(connection.closed)
    }

    @Test
    fun theSameRequestTwice_notifiesOnce_andClosesTheSecondConnection() = runBlocking {
        val first = connection()
        val second = connection()

        handler.handle(IncomingRequest(requestLine("same"), first))
        val keptSecond = handler.handle(IncomingRequest(requestLine("same"), second))
        waitForBackgroundWork()

        assertFalse(keptSecond)
        assertEquals(1, accepted.size)
        assertFalse(first.closed)
        assertTrue(second.closed)
    }

    @Test
    fun tooManyRequests_stopsNotifyingAndClosesTheExtraOnes() = runBlocking {
        val limited = IncomingUnlockRequestRepository(clock = { 1_000L }, maxPending = 1)
        val notified = mutableListOf<PendingUnlockRequest>()
        val limitedHandler = IncomingRequestHandler(limited, { partner }, scope) { notified.add(it) }
        val extra = connection()

        limitedHandler.handle(IncomingRequest(requestLine("a"), connection()))
        limitedHandler.handle(IncomingRequest(requestLine("b"), extra))
        waitForBackgroundWork()

        assertEquals(listOf("a"), notified.map { it.payload.requestId })
        assertTrue(extra.closed)
    }

    @Test
    fun whenThePartnerCannotBeRead_theRequestIsDropped_withoutCrashing() = runBlocking {
        val broken = IncomingRequestHandler(
            repository = repository,
            trustedPartner = { throw IllegalStateException("The storage is not available") },
            scope = scope,
            onAccepted = { accepted.add(it) }
        )
        val connection = connection()

        val kept = broken.handle(IncomingRequest(requestLine(), connection))

        assertFalse(kept)
        assertTrue(accepted.isEmpty())
        assertTrue(connection.closed)
    }

    @Test
    fun whenTheNotificationFails_theRequestIsGivenUp_andTheHandlerDoesNotCrash() = runBlocking {
        val failing = IncomingRequestHandler(
            repository = repository,
            trustedPartner = { partner },
            scope = scope,
            onAccepted = { throw IllegalStateException("No notification possible") }
        )
        val connection = connection()

        val kept = failing.handle(IncomingRequest(requestLine(), connection))
        waitForBackgroundWork()

        // Nobody can tell the user, so the request is removed and its connection is closed
        assertFalse(kept)
        assertTrue(repository.requests.value.isEmpty())
        assertTrue(connection.closed)
    }

    @Test
    fun whenTheNotificationIsNotShown_theRequestIsDiscarded_andItsConnectionIsClosed() = runBlocking {
        val silent = IncomingRequestHandler(
            repository = repository,
            trustedPartner = { partner },
            scope = scope,
            onAccepted = { accepted.add(it); false }
        )
        val connection = connection()

        val kept = silent.handle(IncomingRequest(requestLine(), connection))
        waitForBackgroundWork()

        // The notifier said "false" (notifications off): the requester must not wait for the timeout
        assertFalse(kept)
        assertEquals(1, accepted.size)
        assertTrue(repository.requests.value.isEmpty())
        assertTrue(connection.closed)
    }
}
