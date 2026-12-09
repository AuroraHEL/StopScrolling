package com.example.stopscrolling.bluetooth

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.IOException
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.time.Duration.Companion.milliseconds

/** What the partner phone is doing. */
enum class RfcommServerState {
    /** Not listening. */
    STOPPED,

    /** Waiting for requests. */
    LISTENING,

    /** It could not start, or it stopped by itself (for example Bluetooth was turned off). */
    FAILED
}

/**
 * A request that arrived on the partner phone. The connection stays open until the
 * user decides: call [respond] with the answer, or [close] to give no answer.
 *
 * If nobody decides, the server closes the connection after
 * [RfcommConfig.REQUEST_EXPIRY_MILLIS], because the phone that asked has given up by then.
 * Only the first of [respond], [close] and the expiry has an effect.
 */
class IncomingRequest(
    /** The line that the other phone sent. */
    val line: String,
    private val connection: RfcommConnection
) {

    // true when the request is answered, closed or expired
    private val done = AtomicBoolean(false)
    private val finished = CompletableDeferred<Unit>()

    /** The Bluetooth address of the phone that asked. The service checks it against the trusted partner. */
    val remoteAddress: String get() = connection.remoteAddress

    /**
     * Sends [answer] to the phone that asked and closes the connection.
     * It returns false if the answer could not be sent (for example, the phone gave up
     * or the request is already closed).
     */
    suspend fun respond(answer: String): Boolean {
        if (!done.compareAndSet(false, true)) return false

        return withContext(Dispatchers.IO) {
            try {
                connection.output.write(LineFraming.encode(answer))
                connection.output.flush()
                true
            } catch (_: IOException) {
                false
            } finally {
                connection.close()
                finished.complete(Unit)
            }
        }
    }

    /** Closes the connection without an answer. It runs on a background thread. */
    suspend fun close() {
        if (!done.compareAndSet(false, true)) return

        closeOnIo(connection)
        finished.complete(Unit)
    }

    /** Waits until the request is answered or closed. */
    internal suspend fun awaitFinished() {
        finished.await()
    }
}

/**
 * The partner phone (US-26): waits for phones that connect and gives each request
 * to [start]'s callback. The foreground service of US-24 runs it.
 */
class RfcommServer(
    private val openListener: () -> RfcommListener,
    private val requestReadTimeoutMillis: Long = RfcommConfig.REQUEST_READ_TIMEOUT_MILLIS,
    private val requestExpiryMillis: Long = RfcommConfig.REQUEST_EXPIRY_MILLIS
) {

    private val _state = MutableStateFlow(RfcommServerState.STOPPED)
    val state: StateFlow<RfcommServerState> = _state.asStateFlow()

    // The loop that is running now. A loop that is not this job any more must not touch the state.
    private var job: Job? = null

    /** Starts listening in [scope]. [onRequest] is called for every valid request. */
    @Synchronized
    fun start(scope: CoroutineScope, onRequest: (IncomingRequest) -> Unit) {
        if (job?.isActive == true) return

        job = scope.launch(Dispatchers.IO) { listen(scope, onRequest) }
    }

    /**
     * Stops listening. The listener is closed in the background.
     * Requests that are already open stay open until they are answered or expire.
     */
    @Synchronized
    fun stop() {
        _state.value = RfcommServerState.STOPPED
        // Canceling the loop closes the listener (see listen)
        job?.cancel()
        job = null
    }

    /** Changes the state only if [owner] is the loop that is running now. */
    @Synchronized
    private fun setStateIfOwner(owner: Job?, newState: RfcommServerState) {
        if (job === owner) {
            _state.value = newState
        }
    }

    private suspend fun listen(scope: CoroutineScope, onRequest: (IncomingRequest) -> Unit) {
        val me = currentCoroutineContext()[Job]

        val opened = try {
            openListener()
        } catch (_: Exception) {
            setStateIfOwner(me, RfcommServerState.FAILED)
            return
        }

        try {
            // stop() may have been called while we were opening
            currentCoroutineContext().ensureActive()
            setStateIfOwner(me, RfcommServerState.LISTENING)

            while (true) {
                // accept() waits until a phone connects. If we are canceled (stop() or the
                // scope), the listener is closed, and this makes accept() end.
                val connection = blockingCancellable(onCancel = { opened.close() }) {
                    opened.accept()
                }
                scope.launch(Dispatchers.IO) { readRequest(connection, onRequest) }
            }
        } catch (e: CancellationException) {
            // Stopped on purpose, or the scope ended without a call to stop()
            setStateIfOwner(me, RfcommServerState.STOPPED)
            throw e
        } catch (_: Exception) {
            // The listener broke (for example Bluetooth was turned off) or there is a bug
            setStateIfOwner(me, RfcommServerState.FAILED)
        } finally {
            closeOnIo(opened)
        }
    }

    private suspend fun readRequest(
        connection: RfcommConnection,
        onRequest: (IncomingRequest) -> Unit
    ) {
        val line = try {
            withTimeoutOrNull(requestReadTimeoutMillis.milliseconds) {
                blockingCancellable(onCancel = { connection.close() }) {
                    LineFraming.readLine(connection.input)
                }
            }
        } catch (e: CancellationException) {
            closeOnIo(connection)
            throw e
        } catch (_: Exception) {
            null
        }

        if (line.isNullOrBlank()) {
            // Nothing arrived, too late or not valid: we do not answer
            closeOnIo(connection)
            return
        }

        val request = IncomingRequest(line, connection)
        try {
            onRequest(request)
            // Wait for the answer. If nobody answers in time, the request expires.
            withTimeoutOrNull(requestExpiryMillis.milliseconds) { request.awaitFinished() }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // The callback failed: the finally block closes this connection.
            // The server itself is fine, so it keeps listening.
        } finally {
            // Answered: nothing happens. Expired, failed or canceled: the connection is closed now.
            request.close()
        }
    }
}
