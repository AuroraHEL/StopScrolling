package com.example.stopscrolling.bluetooth

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.IOException
import kotlin.time.Duration.Companion.milliseconds

/* What the partner phone is doing. */
enum class RfcommServerState {
    /* Not listening. */
    STOPPED,

    /* Waiting for requests. */
    LISTENING,

    /* It could not start, or it stopped by itself (for example Bluetooth was turned off). */
    FAILED
}

/*
 * A request that arrived on the partner phone. The connection stays open until the
 * user decides: call [respond] with the answer, or [close] to give no answer.
 */
class IncomingRequest(
    /* The line that the other phone sent. */
    val line: String,
    private val connection: RfcommConnection
) {

    /*
     * Sends [answer] to the phone that asked and closes the connection.
     * It returns false if the answer could not be sent (for example, the phone gave up).
     */
    suspend fun respond(answer: String): Boolean = withContext(Dispatchers.IO) {
        try {
            connection.output.write(LineFraming.encode(answer))
            connection.output.flush()
            true
        } catch (_: IOException) {
            false
        } finally {
            connection.close()
        }
    }

    /* Closes the connection without an answer. */
    fun close() {
        connection.close()
    }
}

/*
 * The partner phone (US-26): waits for phones that connect and gives each request
 * to [start]'s callback. The foreground service of US-24 runs it.
 */
class RfcommServer(
    private val openListener: () -> RfcommListener,
    private val requestReadTimeoutMillis: Long = RfcommConfig.REQUEST_READ_TIMEOUT_MILLIS
) {

    private val _state = MutableStateFlow(RfcommServerState.STOPPED)
    val state: StateFlow<RfcommServerState> = _state.asStateFlow()

    @Volatile
    private var listener: RfcommListener? = null
    private var job: Job? = null

    /* Starts listening in [scope]. [onRequest] is called for every valid request. */
    fun start(scope: CoroutineScope, onRequest: (IncomingRequest) -> Unit) {
        if (job?.isActive == true) return

        job = scope.launch(Dispatchers.IO) { listen(scope, onRequest) }
    }

    /* Stops listening. Requests that are already open stay open. */
    fun stop() {
        // First the state: the loop must see that the stop is on purpose
        _state.value = RfcommServerState.STOPPED
        // Closing the listener makes the waiting accept() end
        listener?.close()
        job?.cancel()
        job = null
    }

    private suspend fun listen(scope: CoroutineScope, onRequest: (IncomingRequest) -> Unit) {
        val opened = try {
            openListener()
        } catch (_: Exception) {
            _state.value = RfcommServerState.FAILED
            return
        }

        if (!currentCoroutineContext().isActive) {
            // stop() was called while we were opening
            closeOnIo(opened)
            return
        }

        listener = opened
        _state.value = RfcommServerState.LISTENING

        try {
            while (true) {
                val connection = opened.accept()
                scope.launch(Dispatchers.IO) { readRequest(connection, onRequest) }
            }
        } catch (_: IOException) {
            // stop() closes the listener on purpose. Any other end is a failure.
            if (_state.value != RfcommServerState.STOPPED) {
                _state.value = RfcommServerState.FAILED
            }
        } finally {
            closeOnIo(opened)
            listener = null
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

        onRequest(IncomingRequest(line, connection))
    }
}
