package com.example.stopscrolling.friendrequest

import com.example.stopscrolling.bluetooth.FakeConnection
import com.example.stopscrolling.bluetooth.IncomingRequest
import com.example.stopscrolling.bluetooth.LineFraming
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.OutputStream

/** US-24: the answer goes back to the phone that asked through the same connection. */
class RfcommUnlockResponseChannelTest {

    private val answer = UnlockMessageCodec.encodeResponse(UnlockResponse.Approved("req-1"))

    private val job = Job()
    private val scope = CoroutineScope(job + Dispatchers.Unconfined)

    private fun channelFor(connection: FakeConnection) =
        RfcommUnlockResponseChannel(IncomingRequest("request line", connection), scope)

    // The closing runs in the background: wait for it before looking at the result
    private suspend fun waitForBackgroundWork() {
        job.children.forEach { it.join() }
    }

    @Test
    fun send_writesTheFramedAnswer_andClosesTheConnection() = runBlocking {
        val output = ByteArrayOutputStream()
        val connection = FakeConnection(output = output)

        val sent = channelFor(connection).send(answer)

        assertTrue(sent)
        assertTrue(output.toByteArray().contentEquals(LineFraming.encode(answer)))
        assertTrue(connection.closed)
    }

    @Test
    fun send_whenThePhoneIsGone_returnsFalse_andClosesTheConnection() = runBlocking {
        val broken = object : OutputStream() {
            override fun write(b: Int) = throw IOException("Broken pipe")
        }
        val connection = FakeConnection(output = broken)

        val sent = channelFor(connection).send(answer)

        assertFalse(sent)
        assertTrue(connection.closed)
    }

    @Test
    fun send_twice_answersOnlyOnce() = runBlocking {
        val output = ByteArrayOutputStream()
        val channel = channelFor(FakeConnection(output = output))

        val first = channel.send(answer)
        val second = channel.send(answer)

        assertTrue(first)
        assertFalse(second)
        assertTrue(output.toByteArray().contentEquals(LineFraming.encode(answer)))
    }

    @Test
    fun close_closesTheConnectionWithoutWritingAnything() = runBlocking {
        val output = ByteArrayOutputStream()
        val connection = FakeConnection(output = output)

        channelFor(connection).close()
        waitForBackgroundWork()

        assertTrue(connection.closed)
        assertEquals(0, output.size())
    }

    @Test
    fun send_afterClose_returnsFalse() = runBlocking {
        val output = ByteArrayOutputStream()
        val channel = channelFor(FakeConnection(output = output))

        channel.close()
        waitForBackgroundWork()
        val sent = channel.send(answer)

        assertFalse(sent)
        assertEquals(0, output.size())
    }
}
