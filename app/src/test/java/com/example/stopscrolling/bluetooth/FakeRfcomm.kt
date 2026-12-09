package com.example.stopscrolling.bluetooth

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.concurrent.CountDownLatch
import java.util.concurrent.LinkedBlockingQueue

/** A connection for tests. It remembers if it was closed. */
class FakeConnection(
    override val remoteAddress: String = "AA:BB:CC:DD:EE:FF",
    override val input: InputStream = ByteArrayInputStream(ByteArray(0)),
    override val output: OutputStream = ByteArrayOutputStream(),
    private val onClose: () -> Unit = {}
) : RfcommConnection {

    @Volatile
    var closed = false
        private set

    override fun close() {
        closed = true
        onClose()
    }
}

/** An input that waits until [release] is called, like a partner that never answers. */
class WaitingInputStream : InputStream() {

    private val latch = CountDownLatch(1)

    override fun read(): Int {
        latch.await()
        throw IOException("The connection was closed")
    }

    fun release() = latch.countDown()
}

/** An output that always fails, like a partner that went away. */
class BrokenOutputStream : OutputStream() {

    override fun write(b: Int) {
        throw IOException("The partner went away")
    }
}

/** A connector for tests: [onConnect] decides what happens. */
class FakeConnector(
    private val onConnect: (String) -> RfcommConnection
) : RfcommConnector {

    var lastAddress: String? = null
        private set

    override suspend fun connect(address: String): RfcommConnection {
        lastAddress = address
        return onConnect(address)
    }
}

/** A listener that fails with an unexpected error (not an IOException), like a bug would. */
class FailingListener : RfcommListener {

    @Volatile
    var closed = false
        private set

    override fun accept(): RfcommConnection = throw IllegalStateException("accept failed")

    override fun close() {
        closed = true
    }
}

/** A listener for tests. Call [incoming] to simulate a phone that connects. */
class FakeListener : RfcommListener {

    private val queue = LinkedBlockingQueue<RfcommConnection>()
    private val closeMarker = FakeConnection()

    @Volatile
    var closed = false
        private set

    fun incoming(connection: RfcommConnection) {
        queue.put(connection)
    }

    override fun accept(): RfcommConnection {
        val next = queue.take()
        if (next === closeMarker) throw IOException("The listener was closed")
        return next
    }

    override fun close() {
        closed = true
        queue.put(closeMarker)
    }
}
