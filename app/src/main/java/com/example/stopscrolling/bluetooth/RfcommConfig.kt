package com.example.stopscrolling.bluetooth

import java.util.UUID

/** Settings shared by the phone that asks and the phone that answers (US-26). */
object RfcommConfig {

    /**
     * Our own id for the service. A phone only answers the connections that use this id.
     * It is the same on every phone that has StopScrolling.
     */
    val SERVICE_UUID: UUID = UUID.fromString("eade0f77-06c3-4b41-8b8a-ea2095ea233f")

    /** The name of the service. Only Bluetooth tools show it. */
    const val SERVICE_NAME = "StopScrolling"

    /** How long the phone that asks waits for the partner to approve or deny. */
    const val DEFAULT_RESPONSE_TIMEOUT_MILLIS = 30_000L

    /**
     * How long the partner phone keeps a request open. After this time the phone that asked
     * has given up, so nobody waits for the answer any more.
     */
    const val REQUEST_EXPIRY_MILLIS = DEFAULT_RESPONSE_TIMEOUT_MILLIS

    /** How long the partner phone waits for the request after a phone has connected. */
    const val REQUEST_READ_TIMEOUT_MILLIS = 10_000L

    /** One message is one line. A longer line is not a valid message. */
    const val MAX_LINE_BYTES = 4_096
}
