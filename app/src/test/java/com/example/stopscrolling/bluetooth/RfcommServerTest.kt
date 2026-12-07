package com.example.stopscrolling.bluetooth

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream

class RfcommServerTest {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    // Scopes with a normal Job: an error that escapes would cancel them
    private val plainScopes = mutableListOf<CoroutineScope>()

    @After
    fun tearDown() {
        scope.cancel()
        plainScopes.forEach { it.cancel() }
    }

    private fun newPlainScope(): CoroutineScope {
        val plainScope = CoroutineScope(Job() + Dispatchers.IO)
        plainScopes.add(plainScope)
        return plainScope
    }

    private fun connectionWith(text: String, output: ByteArrayOutputStream = ByteArrayOutputStream()) =
        FakeConnection(
            input = ByteArrayInputStream(text.toByteArray(Charsets.UTF_8)),
            output = output
        )

    private suspend fun waitForState(server: RfcommServer, state: RfcommServerState) {
        withTimeout(2_000) { server.state.first { it == state } }
    }

    private suspend fun waitUntil(condition: () -> Boolean) {
        withTimeout(2_000) {
            while (!condition()) delay(20)
        }
    }

    @Test
    fun `a request is passed on and the answer is sent back`() {
        runBlocking {
            val listener = FakeListener()
            val server = RfcommServer(openListener = { listener })
            val received = CompletableDeferred<IncomingRequest>()
            server.start(scope) { received.complete(it) }
            waitForState(server, RfcommServerState.LISTENING)

            val sent = ByteArrayOutputStream()
            val connection = connectionWith("ask\n", sent)
            listener.incoming(connection)

            val request = withTimeout(2_000) { received.await() }
            assertEquals("ask", request.line)

            assertTrue(request.respond("APPROVED"))
            assertEquals("APPROVED\n", sent.toString("UTF-8"))
            assertTrue(connection.closed)

            server.stop()
        }
    }

    @Test
    fun `the server keeps listening after a request`() {
        runBlocking {
            val listener = FakeListener()
            val server = RfcommServer(openListener = { listener })
            val lines = mutableListOf<String>()
            val twoRequests = CompletableDeferred<Unit>()
            server.start(scope) { request ->
                synchronized(lines) {
                    lines.add(request.line)
                    if (lines.size == 2) twoRequests.complete(Unit)
                }
            }
            waitForState(server, RfcommServerState.LISTENING)

            listener.incoming(connectionWith("one\n"))
            listener.incoming(connectionWith("two\n"))

            withTimeout(2_000) { twoRequests.await() }
            assertEquals(setOf("one", "two"), synchronized(lines) { lines.toSet() })

            server.stop()
        }
    }

    @Test
    fun `stop closes the listener`() {
        runBlocking {
            val listener = FakeListener()
            val server = RfcommServer(openListener = { listener })
            server.start(scope) { }
            waitForState(server, RfcommServerState.LISTENING)

            server.stop()

            assertEquals(RfcommServerState.STOPPED, server.state.value)
            // The listener is closed in the background, so we wait for it
            waitUntil { listener.closed }
        }
    }

    @Test
    fun `canceling the scope without stop closes the listener`() {
        runBlocking {
            val listener = FakeListener()
            val server = RfcommServer(openListener = { listener })
            val ownScope = newPlainScope()
            server.start(ownScope) { }
            waitForState(server, RfcommServerState.LISTENING)

            // The service is gone and nobody called stop()
            ownScope.cancel()

            waitUntil { listener.closed }
            waitForState(server, RfcommServerState.STOPPED)
        }
    }

    @Test
    fun `a quick stop and start keeps the new listener open`() {
        runBlocking {
            val first = FakeListener()
            val second = FakeListener()
            val listeners = ArrayDeque(listOf(first, second))
            val server = RfcommServer(
                openListener = { synchronized(listeners) { listeners.removeFirst() } }
            )
            val received = CompletableDeferred<IncomingRequest>()

            server.start(scope) { }
            waitForState(server, RfcommServerState.LISTENING)

            // Restart at once, without waiting for the old loop to finish
            server.stop()
            server.start(scope) { received.complete(it) }
            waitForState(server, RfcommServerState.LISTENING)
            waitUntil { first.closed }

            // The old loop must not close the new listener or change the state
            assertFalse(second.closed)
            assertEquals(RfcommServerState.LISTENING, server.state.value)

            // The new listener still works
            second.incoming(connectionWith("ping\n"))
            assertEquals("ping", withTimeout(2_000) { received.await() }.line)

            server.stop()
        }
    }

    @Test
    fun `the server fails if the listener cannot be opened`() {
        runBlocking {
            val server = RfcommServer(
                openListener = { throw RfcommException(RfcommError.BLUETOOTH_OFF) }
            )

            server.start(scope) { }

            waitForState(server, RfcommServerState.FAILED)
        }
    }

    @Test
    fun `an unexpected error in accept moves the server to FAILED and keeps the scope alive`() {
        runBlocking {
            val listener = FailingListener()
            val server = RfcommServer(openListener = { listener })
            val ownScope = newPlainScope()

            server.start(ownScope) { }

            waitForState(server, RfcommServerState.FAILED)
            waitUntil { listener.closed }
            assertTrue(ownScope.isActive)
        }
    }

    @Test
    fun `an error in the callback closes that connection and the server keeps listening`() {
        runBlocking {
            val listener = FakeListener()
            val server = RfcommServer(openListener = { listener })
            val ownScope = newPlainScope()
            val good = CompletableDeferred<IncomingRequest>()
            server.start(ownScope) { request ->
                if (request.line == "bad") throw IllegalStateException("callback failed")
                good.complete(request)
            }
            waitForState(server, RfcommServerState.LISTENING)

            val badConnection = connectionWith("bad\n")
            listener.incoming(badConnection)

            waitUntil { badConnection.closed }
            assertTrue(ownScope.isActive)

            // The next request still arrives
            listener.incoming(connectionWith("good\n"))
            assertEquals("good", withTimeout(2_000) { good.await() }.line)
            assertEquals(RfcommServerState.LISTENING, server.state.value)

            server.stop()
        }
    }

    @Test
    fun `a request that nobody answers is closed after the expiry time`() {
        runBlocking {
            val listener = FakeListener()
            val server = RfcommServer(
                openListener = { listener },
                requestExpiryMillis = 200
            )
            val received = CompletableDeferred<IncomingRequest>()
            server.start(scope) { received.complete(it) }
            waitForState(server, RfcommServerState.LISTENING)

            val sent = ByteArrayOutputStream()
            val connection = connectionWith("ask\n", sent)
            listener.incoming(connection)
            val request = withTimeout(2_000) { received.await() }

            waitUntil { connection.closed }

            // Too late: the phone that asked has given up
            assertFalse(request.respond("APPROVED"))
            assertEquals("", sent.toString("UTF-8"))

            server.stop()
        }
    }

    @Test
    fun `a phone that sends nothing is closed after the timeout`() {
        runBlocking {
            val listener = FakeListener()
            val server = RfcommServer(
                openListener = { listener },
                requestReadTimeoutMillis = 200
            )
            val received = CompletableDeferred<IncomingRequest>()
            server.start(scope) { received.complete(it) }
            waitForState(server, RfcommServerState.LISTENING)

            val waiting = WaitingInputStream()
            val connection = FakeConnection(input = waiting, onClose = { waiting.release() })
            listener.incoming(connection)

            waitUntil { connection.closed }
            assertFalse(received.isCompleted)

            server.stop()
        }
    }

    @Test
    fun `an empty request is closed and not passed on`() {
        runBlocking {
            val listener = FakeListener()
            val server = RfcommServer(openListener = { listener })
            val received = CompletableDeferred<IncomingRequest>()
            server.start(scope) { received.complete(it) }
            waitForState(server, RfcommServerState.LISTENING)

            val connection = connectionWith("\n")
            listener.incoming(connection)

            waitUntil { connection.closed }
            assertFalse(received.isCompleted)

            server.stop()
        }
    }

    @Test
    fun `respond returns false when the answer cannot be sent`() {
        runBlocking {
            val connection = FakeConnection(output = BrokenOutputStream())
            val request = IncomingRequest("ask", connection)

            assertFalse(request.respond("APPROVED"))
            assertTrue(connection.closed)
        }
    }

    @Test
    fun `a second answer is not sent`() {
        runBlocking {
            val sent = ByteArrayOutputStream()
            val request = IncomingRequest("ask", FakeConnection(output = sent))

            assertTrue(request.respond("APPROVED"))
            assertFalse(request.respond("DENIED"))

            assertEquals("APPROVED\n", sent.toString("UTF-8"))
        }
    }

    @Test
    fun `close ends the request without an answer`() {
        runBlocking {
            val sent = ByteArrayOutputStream()
            val connection = FakeConnection(output = sent)
            val request = IncomingRequest("ask", connection)

            request.close()

            assertTrue(connection.closed)
            assertFalse(request.respond("APPROVED"))
            assertEquals("", sent.toString("UTF-8"))
        }
    }

    @Test
    fun `the request knows the address of the phone that asked`() {
        val request = IncomingRequest("ask", FakeConnection(remoteAddress = "11:22:33:44:55:66"))

        assertEquals("11:22:33:44:55:66", request.remoteAddress)
    }
}
