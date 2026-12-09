package com.example.stopscrolling.friendrequest

/**
 * The messages of the Bluetooth unlock flow (US-23, US-24, US-25), written as one line of JSON.
 * [com.example.stopscrolling.bluetooth.LineFraming] sends the line, this class makes and reads it.
 *
 * The phone that asks and the phone that answers MUST use this class, so that both sides
 * agree on the format.
 *
 * Request (the phone that asks sends it):
 * `{"type":"unlock_request","version":1,"requestId":"...","groupName":"...","extensionMinutes":15,"timestampMillis":1700000000000}`
 *
 * Response (the partner phone answers):
 * `{"type":"unlock_response","version":1,"requestId":"...","decision":"approved"}`
 * where decision is "approved" or "denied".
 *
 * The parse functions return null for anything that is not a valid message of the right type
 * and version. Fields that we do not know are ignored, so a later version can add fields.
 */
object UnlockMessageCodec {

    const val PROTOCOL_VERSION = 1

    const val TYPE_REQUEST = "unlock_request"
    const val TYPE_RESPONSE = "unlock_response"

    const val DECISION_APPROVED = "approved"
    const val DECISION_DENIED = "denied"

    /* A request id is a UUID (36 characters). A longer id is not a valid message. */
    const val MAX_REQUEST_ID_LENGTH = 64

    /* A longer group name is not a valid message (the notification would be too big). */
    const val MAX_GROUP_NAME_LENGTH = 100

    /* The partner phone never accepts more than one day: nobody needs it, and it blocks nonsense. */
    const val MAX_EXTENSION_MINUTES = 24 * 60

    fun encodeRequest(payload: UnlockRequestPayload): String = FlatJson.write(
        linkedMapOf(
            "type" to TYPE_REQUEST,
            "version" to PROTOCOL_VERSION,
            "requestId" to payload.requestId,
            "groupName" to payload.groupName,
            "extensionMinutes" to payload.extensionMinutes,
            "timestampMillis" to payload.timestampMillis
        )
    )

    fun parseRequest(line: String): UnlockRequestPayload? {
        val fields = FlatJson.read(line) ?: return null

        if (fields["type"] != TYPE_REQUEST) return null
        if (fields["version"] != PROTOCOL_VERSION.toLong()) return null

        val requestId = fields["requestId"] as? String ?: return null
        val groupName = fields["groupName"] as? String ?: return null
        val extensionMinutes = fields["extensionMinutes"] as? Long ?: return null
        val timestampMillis = fields["timestampMillis"] as? Long ?: return null

        if (requestId.isBlank() || requestId.length > MAX_REQUEST_ID_LENGTH) return null
        if (groupName.isBlank() || groupName.length > MAX_GROUP_NAME_LENGTH) return null
        if (extensionMinutes !in 1L..MAX_EXTENSION_MINUTES.toLong()) return null

        return UnlockRequestPayload(
            requestId = requestId,
            groupName = groupName,
            extensionMinutes = extensionMinutes.toInt(),
            timestampMillis = timestampMillis
        )
    }

    fun encodeResponse(response: UnlockResponse): String {
        val decision = when (response) {
            is UnlockResponse.Approved -> DECISION_APPROVED
            is UnlockResponse.Denied -> DECISION_DENIED
        }

        return FlatJson.write(
            linkedMapOf(
                "type" to TYPE_RESPONSE,
                "version" to PROTOCOL_VERSION,
                "requestId" to response.requestId,
                "decision" to decision
            )
        )
    }

    fun parseResponse(line: String): UnlockResponse? {
        val fields = FlatJson.read(line) ?: return null

        if (fields["type"] != TYPE_RESPONSE) return null
        if (fields["version"] != PROTOCOL_VERSION.toLong()) return null

        val requestId = fields["requestId"] as? String ?: return null
        if (requestId.isBlank() || requestId.length > MAX_REQUEST_ID_LENGTH) return null

        return when (fields["decision"]) {
            DECISION_APPROVED -> UnlockResponse.Approved(requestId)
            DECISION_DENIED -> UnlockResponse.Denied(requestId)
            else -> null
        }
    }
}
