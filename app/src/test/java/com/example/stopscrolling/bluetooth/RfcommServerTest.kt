package com.example.stopscrolling.bluetooth

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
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

    @After
    fun tearDown() {
        scope.cancel()
    }

    private fun connectionWith(text: String, output: ByteArrayOutputStream = ByteArrayOutputStream()) =
        FakeConnection(
            input = ByteArrayInputStream(text.toByteArray(Charsets.UTF_8)),
            output = output
        )

    private suspend fun waitForState(server: RfcommServer, state: RfcommServerState) {
        withTimeout(2_000) { server.state.first { it == state } }
    }

    private suspend fun waitUntilClosed(connection: FakeConnection) {
        withTimeout(2_000) {
            while (!connection.closed) delay(20)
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
            assertTrue(listener.closed)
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

            waitUntilClosed(connection)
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

            waitUntilClosed(connection)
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
}
