package com.example.stopscrolling.friendrequest

import com.example.stopscrolling.bluetooth.RfcommConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * The way to answer one request on the partner phone (US-24).
 *
 * In the app it is the open Bluetooth connection ([RfcommUnlockResponseChannel]).
 * In the tests it is a fake, so that no phone is needed.
 */
interface UnlockResponseChannel {

    /* Sends one line to the phone that asked. Returns false if it could not be sent. */
    suspend fun send(line: String): Boolean

    /* Closes the connection without an answer. */
    fun close()
}

/** A request from a friend that waits for the answer of the user (US-24). */
data class PendingUnlockRequest(
    val payload: UnlockRequestPayload,
    /* The Bluetooth name of the phone that asked. It can be unknown. */
    val requesterName: String?,
    /* When this phone received the request. We never use the clock of the other phone. */
    val receivedAtMillis: Long
)

/** What happened to a line that arrived from another phone. */
sealed interface ReceiveResult {
    data class Accepted(val request: PendingUnlockRequest) : ReceiveResult

    /* It is not a valid request. The connection is closed without an answer. */
    data object Invalid : ReceiveResult

    /* This request id is already waiting, or was already answered. */
    data object Duplicate : ReceiveResult

    /* Too many requests wait for an answer. The connection is closed without an answer. */
    data object TooManyPending : ReceiveResult
}

/** What happened when the user pressed Approve or Deny. */
sealed interface DecisionResult {

    /* The answer was sent to the phone that asked. */
    data class Sent(val approved: Boolean) : DecisionResult

    /* The answer could not be sent (the other phone gave up or went out of range). */
    data object SendFailed : DecisionResult

    /* Too late: the request expired. Nothing was sent. */
    data object Expired : DecisionResult

    /* No such request: it was already answered, or it never existed. */
    data object NotFound : DecisionResult
}

/**
 * Keeps the requests that wait for the answer of the user on the partner phone (US-24).
 *
 * The listening service puts the requests in with [receive]. The approval screen reads them
 * and answers with [decide]. Everything is in memory: a request lives as long as its
 * Bluetooth connection, so it makes no sense to keep it after the app is stopped.
 *
 * Rules:
 * - A request is answered only once: [decide] removes it before it sends anything, so a double
 *   tap or two screens cannot send two answers.
 * - A request that is older than [expiryMillis] cannot be answered. The phone that asked has
 *   stopped waiting after the same time (30 seconds), and the Bluetooth server has closed the
 *   connection, so the answer would be useless.
 * - A request id that is waiting or was already answered is refused again (no replay).
 * - Only [maxPending] requests can wait at the same time, so a phone cannot flood the user.
 */
class IncomingUnlockRequestRepository(
    private val clock: () -> Long = { System.currentTimeMillis() },
    // The Bluetooth server closes the connection after the same time (RfcommConfig)
    private val expiryMillis: Long = RfcommConfig.REQUEST_EXPIRY_MILLIS,
    private val maxPending: Int = MAX_PENDING_REQUESTS
) {

    private class Entry(
        val request: PendingUnlockRequest,
        val channel: UnlockResponseChannel
    )

    private val lock = Any()
    private val entries = LinkedHashMap<String, Entry>()

    // The ids that were answered or expired. The oldest ones are forgotten.
    private val handledIds = LinkedHashSet<String>()

    private val _requests = MutableStateFlow<List<PendingUnlockRequest>>(emptyList())

    /** The requests that still wait for an answer, from the oldest to the newest. */
    val requests: StateFlow<List<PendingUnlockRequest>> = _requests.asStateFlow()

    /**
     * Reads [line] from another phone and keeps the request if it is valid.
     * In every other case [channel] is closed without an answer.
     */
    fun receive(
        line: String,
        requesterName: String?,
        channel: UnlockResponseChannel
    ): ReceiveResult {
        val payload = UnlockMessageCodec.parseRequest(line)

        if (payload == null) {
            channel.close()
            return ReceiveResult.Invalid
        }

        val now = clock()
        val expired = mutableListOf<UnlockResponseChannel>()

        val result = synchronized(lock) {
            removeExpiredLocked(now, expired)

            when {
                payload.requestId in entries || payload.requestId in handledIds ->
                    ReceiveResult.Duplicate

                entries.size >= maxPending -> ReceiveResult.TooManyPending

                else -> {
                    val request = PendingUnlockRequest(
                        payload = payload,
                        requesterName = requesterName?.takeIf { it.isNotBlank() },
                        receivedAtMillis = now
                    )
                    entries[payload.requestId] = Entry(request, channel)
                    publishLocked()
                    ReceiveResult.Accepted(request)
                }
            }
        }

        // Closing a Bluetooth connection can take time: never inside the lock
        expired.forEach { it.close() }
        if (result !is ReceiveResult.Accepted) channel.close()

        return result
    }

    /** The request that waits with this id, or null if it was answered, expired or is unknown. */
    fun find(requestId: String): PendingUnlockRequest? {
        val now = clock()
        val expired = mutableListOf<UnlockResponseChannel>()

        val request = synchronized(lock) {
            removeExpiredLocked(now, expired)
            entries[requestId]?.request
        }

        expired.forEach { it.close() }
        return request
    }

    /** How many milliseconds are left to answer [request]. 0 when it is too late. */
    fun remainingMillis(request: PendingUnlockRequest): Long {
        val left = request.receivedAtMillis + expiryMillis - clock()
        return left.coerceAtLeast(0L)
    }

    /** Sends the answer of the user: Approve ([approve] true) or Deny. */
    suspend fun decide(requestId: String, approve: Boolean): DecisionResult {
        val now = clock()

        val entry = synchronized(lock) {
            val found = entries.remove(requestId) ?: return DecisionResult.NotFound
            rememberHandledLocked(requestId)
            publishLocked()
            found
        }

        if (now - entry.request.receivedAtMillis >= expiryMillis) {
            entry.channel.close()
            return DecisionResult.Expired
        }

        val response = if (approve) {
            UnlockResponse.Approved(requestId)
        } else {
            UnlockResponse.Denied(requestId)
        }

        val sent = entry.channel.send(UnlockMessageCodec.encodeResponse(response))

        return if (sent) DecisionResult.Sent(approve) else DecisionResult.SendFailed
    }

    /**
     * Gives up a request without an answer: it is removed and its connection is closed.
     * It is used when the user cannot be told about the request (for example the notification failed).
     */
    fun discard(requestId: String) {
        val entry = synchronized(lock) {
            val found = entries.remove(requestId) ?: return
            rememberHandledLocked(requestId)
            publishLocked()
            found
        }

        entry.channel.close()
    }

    /** Closes every connection without an answer, for example when the service stops. */
    fun closeAll() {
        val channels = synchronized(lock) {
            val all = entries.values.map { it.channel }
            entries.keys.forEach { rememberHandledLocked(it) }
            entries.clear()
            publishLocked()
            all
        }

        channels.forEach { it.close() }
    }

    private fun removeExpiredLocked(now: Long, expiredChannels: MutableList<UnlockResponseChannel>) {
        val iterator = entries.entries.iterator()

        while (iterator.hasNext()) {
            val (id, entry) = iterator.next()

            if (now - entry.request.receivedAtMillis >= expiryMillis) {
                iterator.remove()
                rememberHandledLocked(id)
                expiredChannels.add(entry.channel)
            }
        }

        publishLocked()
    }

    private fun rememberHandledLocked(requestId: String) {
        handledIds.add(requestId)

        while (handledIds.size > MAX_REMEMBERED_IDS) {
            handledIds.remove(handledIds.first())
        }
    }

    private fun publishLocked() {
        _requests.value = entries.values.map { it.request }
    }

    companion object {
        const val MAX_PENDING_REQUESTS = 5
        const val MAX_REMEMBERED_IDS = 100
    }
}
