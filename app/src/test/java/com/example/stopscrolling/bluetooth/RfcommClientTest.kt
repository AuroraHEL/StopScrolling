package com.example.stopscrolling.bluetooth

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException

class RfcommClientTest {

    private val address = "AA:BB:CC:DD:EE:FF"

    private fun answer(text: String) = ByteArrayInputStream(text.toByteArray(Charsets.UTF_8))

    // The failure inside [result]. The test fails if the request worked.
    private fun failureOf(result: RfcommResult): RfcommResult.Failure {
        return result as RfcommResult.Failure
    }

    @Test
    fun `a request sends one line and returns the answer`() {
        runBlocking {
            val sent = ByteArrayOutputStream()
            val connection = FakeConnection(input = answer("APPROVED\n"), output = sent)
            val connector = FakeConnector { connection }

            val result = RfcommClient(connector).request(address, "hello")

            assertEquals(RfcommResult.Response("APPROVED"), result)
            assertEquals("hello\n", sent.toString("UTF-8"))
            assertEquals(address, connector.lastAddress)
            assertTrue(connection.closed)
        }
    }

    @Test
    fun `new lines in the request are removed before sending`() {
        runBlocking {
            val sent = ByteArrayOutputStream()
            val connection = FakeConnection(input = answer("ok\n"), output = sent)

            RfcommClient(FakeConnector { connection }).request(address, "a\nb")

            assertEquals("a b\n", sent.toString("UTF-8"))
        }
    }

    @Test
    fun `a partner that cannot be reached is offline`() {
        runBlocking {
            val connector = FakeConnector { throw IOException("Connection refused") }

            val result = RfcommClient(connector).request(address, "hello")

            assertEquals(RfcommError.PARTNER_OFFLINE, failureOf(result).error)
        }
    }

    @Test
    fun `the error of the connector is kept`() {
        runBlocking {
            val connector = FakeConnector {
                throw RfcommException(RfcommError.BLUETOOTH_OFF, "Bluetooth is turned off")
            }

            val result = RfcommClient(connector).request(address, "hello")

            assertEquals(RfcommError.BLUETOOTH_OFF, failureOf(result).error)
            assertEquals("Bluetooth is turned off", failureOf(result).details)
        }
    }

    @Test
    fun `a missing permission is reported`() {
        runBlocking {
            val connector = FakeConnector { throw SecurityException("No BLUETOOTH_CONNECT") }

            val result = RfcommClient(connector).request(address, "hello")

            assertEquals(RfcommError.PERMISSION_DENIED, failureOf(result).error)
        }
    }

    @Test
    fun `no answer in time is a timeout and the connection is closed`() {
        runBlocking {
            val waiting = WaitingInputStream()
            val connection = FakeConnection(input = waiting, onClose = { waiting.release() })

            val result = RfcommClient(FakeConnector { connection })
                .request(address, "hello", timeoutMillis = 200)

            assertEquals(RfcommError.TIMEOUT, failureOf(result).error)
            assertTrue(connection.closed)
        }
    }

    @Test
    fun `a partner that closes without answering is a lost connection`() {
        runBlocking {
            val connection = FakeConnection(input = answer(""))

            val result = RfcommClient(FakeConnector { connection }).request(address, "hello")

            assertEquals(RfcommError.CONNECTION_LOST, failureOf(result).error)
            assertTrue(connection.closed)
        }
    }

    @Test
    fun `an error while sending is a lost connection`() {
        runBlocking {
            val connection = FakeConnection(output = BrokenOutputStream())

            val result = RfcommClient(FakeConnector { connection }).request(address, "hello")

            assertEquals(RfcommError.CONNECTION_LOST, failureOf(result).error)
            assertTrue(connection.closed)
        }
    }

    @Test
    fun `an empty answer is not valid`() {
        runBlocking {
            val connection = FakeConnection(input = answer("\n"))

            val result = RfcommClient(FakeConnector { connection }).request(address, "hello")

            assertEquals(RfcommError.INVALID_RESPONSE, failureOf(result).error)
        }
    }

    @Test
    fun `an answer that is too long is not valid`() {
        runBlocking {
            val tooLong = "a".repeat(RfcommConfig.MAX_LINE_BYTES + 1) + "\n"
            val connection = FakeConnection(input = answer(tooLong))

            val result = RfcommClient(FakeConnector { connection }).request(address, "hello")

            assertEquals(RfcommError.INVALID_RESPONSE, failureOf(result).error)
            assertTrue(connection.closed)
        }
    }
}
