package com.example.stopscrolling.bluetooth

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import java.io.Closeable

/**
 * Runs [block] on a background thread and waits for the result.
 *
 * A Bluetooth read or connect waits until something happens, and a coroutine cannot
 * stop it. So when the coroutine is canceled (for example by a timeout), we call
 * [onCancel]. It must close the connection: this makes the waiting call end.
 */
internal suspend fun <T> blockingCancellable(
    onCancel: () -> Unit,
    block: () -> T
): T = coroutineScope {
    // runCatching keeps an error inside the result, so it does not cancel the whole scope
    val work = async(Dispatchers.IO) { runCatching(block) }

    val result = try {
        work.await()
    } catch (e: CancellationException) {
        onCancel()
        throw e
    }

    result.getOrThrow()
}

/**
 * Closes [closeable] on a background thread, because closing a Bluetooth socket can wait.
 * [NonCancellable] makes it work also when the coroutine is already canceled,
 * for example inside a finally block.
 */
internal suspend fun closeOnIo(closeable: Closeable) {
    withContext(NonCancellable + Dispatchers.IO) {
        closeable.close()
    }
}
