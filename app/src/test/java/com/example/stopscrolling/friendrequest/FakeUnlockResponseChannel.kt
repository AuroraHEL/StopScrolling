package com.example.stopscrolling.friendrequest

/**
 * A channel for tests: it keeps what was sent, and [sendResult] decides if the sending works.
 * [onSend] lets a test act at the moment of the sending (for example to answer twice).
 */
class FakeUnlockResponseChannel(
    var sendResult: Boolean = true,
    var onSend: () -> Unit = {}
) : UnlockResponseChannel {

    val sentLines = mutableListOf<String>()

    @Volatile
    var closed = false
        private set

    override suspend fun send(line: String): Boolean {
        onSend()
        sentLines.add(line)
        return sendResult
    }

    override fun close() {
        closed = true
    }
}
