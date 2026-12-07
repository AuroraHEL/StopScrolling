package com.example.stopscrolling.bluetooth

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeoutOrNull
import java.io.IOException
import kotlin.time.Duration.Companion.milliseconds

/**
 * The phone that asks (US-26): sends one line to the partner and waits for one line back.
 *
 * It never throws because of Bluetooth problems: every problem is a [RfcommResult.Failure].
 * It can be canceled at any time, and the connection is always closed.
 */
class RfcommClient(private val connector: RfcommConnector) {

    /**
     * Sends [line] to the paired phone with the Bluetooth [address] and waits
     * at most [timeoutMillis] for the answer.
     */
    suspend fun request(
        address: String,
        line: String,
        timeoutMillis: Long = RfcommConfig.DEFAULT_RESPONSE_TIMEOUT_MILLIS
    ): RfcommResult {
        return withTimeoutOrNull(timeoutMillis.milliseconds) { exchange(address, line) }
            ?: RfcommResult.Failure(RfcommError.TIMEOUT, "The partner did not answer in time")
    }

    private suspend fun exchange(address: String, line: String): RfcommResult {
        val connection = try {
            connector.connect(address)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // The phone is off, out of range, or our app is not running on it
            return failureOf(e, errorForIo = RfcommError.PARTNER_OFFLINE)
        }

        try {
            blockingCancellable(onCancel = { connection.close() }) {
                connection.output.write(LineFraming.encode(line))
                connection.output.flush()
            }

            val answer = blockingCancellable(onCancel = { connection.close() }) {
                LineFraming.readLine(connection.input)
            }

            return when {
                answer == null -> RfcommResult.Failure(
                    RfcommError.CONNECTION_LOST,
                    "The partner closed the connection without an answer"
                )
                answer.isBlank() -> RfcommResult.Failure(
                    RfcommError.INVALID_RESPONSE,
                    "The answer was empty"
                )
                else -> RfcommResult.Response(answer)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            return failureOf(e, errorForIo = RfcommError.CONNECTION_LOST)
        } finally {
            closeOnIo(connection)
        }
    }

    /** Turns an exception into a failure. [errorForIo] is used for a plain IOException. */
    private fun failureOf(e: Exception, errorForIo: RfcommError): RfcommResult.Failure {
        // The more precise exceptions come first: they are also IOExceptions
        val error = when (e) {
            is RfcommException -> e.error
            is InvalidLineException -> RfcommError.INVALID_RESPONSE
            is SecurityException -> RfcommError.PERMISSION_DENIED
            is IOException -> errorForIo
            else -> RfcommError.UNKNOWN
        }
        return RfcommResult.Failure(error, e.message)
    }
}
