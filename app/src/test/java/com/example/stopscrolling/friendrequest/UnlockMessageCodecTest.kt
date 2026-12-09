package com.example.stopscrolling.friendrequest

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** US-24: parsing of the incoming requests and the format of the answers. */
class UnlockMessageCodecTest {

    private val request = UnlockRequestPayload(
        requestId = "3f2b8c1e-0000-4000-8000-123456789abc",
        groupName = "Social Media",
        extensionMinutes = 15,
        timestampMillis = 1_700_000_000_000L
    )

    private fun requestLine(
        type: String = "unlock_request",
        version: String = "1",
        requestId: String = "\"abc-123\"",
        groupName: String = "\"Social Media\"",
        extensionMinutes: String = "15",
        timestampMillis: String = "1700000000000",
        extra: String = ""
    ) = """{"type":"$type","version":$version,"requestId":$requestId,""" +
        """"groupName":$groupName,"extensionMinutes":$extensionMinutes,""" +
        """"timestampMillis":$timestampMillis$extra}"""

    // ---------- Request ----------

    @Test
    fun request_hasTheDocumentedFormat() {
        assertEquals(
            """{"type":"unlock_request","version":1,"requestId":"3f2b8c1e-0000-4000-8000-123456789abc",""" +
                """"groupName":"Social Media","extensionMinutes":15,"timestampMillis":1700000000000}""",
            UnlockMessageCodec.encodeRequest(request)
        )
    }

    @Test
    fun request_roundTrip_keepsEveryField() {
        assertEquals(request, UnlockMessageCodec.parseRequest(UnlockMessageCodec.encodeRequest(request)))
    }

    @Test
    fun request_roundTrip_keepsDifficultGroupNames() {
        val names = listOf("Réseaux \"sociaux\"", "A\\B", "Jeux 🎮", "two\nlines", "  spaces  ")

        for (name in names) {
            val payload = request.copy(groupName = name)
            val line = UnlockMessageCodec.encodeRequest(payload)

            assertTrue("The message must stay on one line", '\n' !in line && '\r' !in line)
            assertEquals(payload, UnlockMessageCodec.parseRequest(line))
        }
    }

    @Test
    fun request_validLine_isParsed() {
        val parsed = UnlockMessageCodec.parseRequest(requestLine())

        assertEquals(
            UnlockRequestPayload("abc-123", "Social Media", 15, 1_700_000_000_000L),
            parsed
        )
    }

    @Test
    fun request_unknownFieldsAreIgnored() {
        val parsed = UnlockMessageCodec.parseRequest(
            requestLine(extra = ""","futureField":"x","other":42""")
        )

        assertNotNull(parsed)
        assertEquals("abc-123", parsed?.requestId)
    }

    @Test
    fun request_withAnotherTypeOrVersion_isNotValid() {
        assertNull(UnlockMessageCodec.parseRequest(requestLine(type = "unlock_response")))
        assertNull(UnlockMessageCodec.parseRequest(requestLine(type = "hello")))
        assertNull(UnlockMessageCodec.parseRequest(requestLine(version = "2")))
        assertNull(UnlockMessageCodec.parseRequest(requestLine(version = "0")))
        assertNull(UnlockMessageCodec.parseRequest(requestLine(version = "\"1\"")))
    }

    @Test
    fun request_withAMissingField_isNotValid() {
        val full = requestLine()

        for (field in listOf("type", "version", "requestId", "groupName", "extensionMinutes", "timestampMillis")) {
            val without = FlatJson.read(full)!!.filterKeys { it != field }
                .entries.joinToString(",", "{", "}") { (key, value) ->
                    val rendered = if (value is String) "\"$value\"" else value.toString()
                    "\"$key\":$rendered"
                }

            assertNull("A request without $field must be refused", UnlockMessageCodec.parseRequest(without))
        }
    }

    @Test
    fun request_withTheWrongTypeOfValue_isNotValid() {
        assertNull(UnlockMessageCodec.parseRequest(requestLine(requestId = "12")))
        assertNull(UnlockMessageCodec.parseRequest(requestLine(groupName = "true")))
        assertNull(UnlockMessageCodec.parseRequest(requestLine(extensionMinutes = "\"15\"")))
        assertNull(UnlockMessageCodec.parseRequest(requestLine(extensionMinutes = "15.5")))
        assertNull(UnlockMessageCodec.parseRequest(requestLine(timestampMillis = "\"now\"")))
        assertNull(UnlockMessageCodec.parseRequest(requestLine(requestId = "null")))
    }

    @Test
    fun request_withBlankOrTooLongTexts_isNotValid() {
        assertNull(UnlockMessageCodec.parseRequest(requestLine(requestId = "\"\"")))
        assertNull(UnlockMessageCodec.parseRequest(requestLine(requestId = "\"   \"")))
        assertNull(UnlockMessageCodec.parseRequest(requestLine(groupName = "\"\"")))
        assertNull(UnlockMessageCodec.parseRequest(requestLine(groupName = "\"  \"")))

        val longId = "x".repeat(UnlockMessageCodec.MAX_REQUEST_ID_LENGTH + 1)
        assertNull(UnlockMessageCodec.parseRequest(requestLine(requestId = "\"$longId\"")))

        val longName = "x".repeat(UnlockMessageCodec.MAX_GROUP_NAME_LENGTH + 1)
        assertNull(UnlockMessageCodec.parseRequest(requestLine(groupName = "\"$longName\"")))
    }

    @Test
    fun request_withTextsAtTheLimit_isValid() {
        val id = "x".repeat(UnlockMessageCodec.MAX_REQUEST_ID_LENGTH)
        val name = "x".repeat(UnlockMessageCodec.MAX_GROUP_NAME_LENGTH)

        val parsed = UnlockMessageCodec.parseRequest(
            requestLine(requestId = "\"$id\"", groupName = "\"$name\"")
        )

        assertEquals(id, parsed?.requestId)
        assertEquals(name, parsed?.groupName)
    }

    @Test
    fun request_extensionMinutesMustBeBetweenOneAndOneDay() {
        assertNull(UnlockMessageCodec.parseRequest(requestLine(extensionMinutes = "0")))
        assertNull(UnlockMessageCodec.parseRequest(requestLine(extensionMinutes = "-15")))
        assertNull(UnlockMessageCodec.parseRequest(requestLine(extensionMinutes = "1441")))
        assertNull(UnlockMessageCodec.parseRequest(requestLine(extensionMinutes = "99999999999")))

        assertEquals(1, UnlockMessageCodec.parseRequest(requestLine(extensionMinutes = "1"))?.extensionMinutes)
        assertEquals(1440, UnlockMessageCodec.parseRequest(requestLine(extensionMinutes = "1440"))?.extensionMinutes)
    }

    @Test
    fun request_garbageIsNotValid() {
        listOf("", "   ", "hello", "{", "[]", "null", """{"type":"unlock_request"}""", "\u0000\u0001").forEach {
            assertNull("should be invalid: $it", UnlockMessageCodec.parseRequest(it))
        }
    }

    @Test
    fun request_aResponseLineIsNotARequest() {
        val response = UnlockMessageCodec.encodeResponse(UnlockResponse.Approved("abc"))

        assertNull(UnlockMessageCodec.parseRequest(response))
    }

    // ---------- Response ----------

    @Test
    fun response_hasTheDocumentedFormat() {
        assertEquals(
            """{"type":"unlock_response","version":1,"requestId":"abc","decision":"approved"}""",
            UnlockMessageCodec.encodeResponse(UnlockResponse.Approved("abc"))
        )
        assertEquals(
            """{"type":"unlock_response","version":1,"requestId":"abc","decision":"denied"}""",
            UnlockMessageCodec.encodeResponse(UnlockResponse.Denied("abc"))
        )
    }

    @Test
    fun response_roundTrip_keepsTheDecisionAndTheId() {
        val approved = UnlockResponse.Approved("id-1")
        val denied = UnlockResponse.Denied("id-2")

        assertEquals(approved, UnlockMessageCodec.parseResponse(UnlockMessageCodec.encodeResponse(approved)))
        assertEquals(denied, UnlockMessageCodec.parseResponse(UnlockMessageCodec.encodeResponse(denied)))
    }

    @Test
    fun response_withAnUnknownDecision_isNotValid() {
        val line = """{"type":"unlock_response","version":1,"requestId":"abc","decision":"maybe"}"""

        assertNull(UnlockMessageCodec.parseResponse(line))
    }

    @Test
    fun response_withAnotherTypeVersionOrMissingField_isNotValid() {
        assertNull(UnlockMessageCodec.parseResponse(
            """{"type":"unlock_request","version":1,"requestId":"abc","decision":"approved"}"""
        ))
        assertNull(UnlockMessageCodec.parseResponse(
            """{"type":"unlock_response","version":2,"requestId":"abc","decision":"approved"}"""
        ))
        assertNull(UnlockMessageCodec.parseResponse(
            """{"type":"unlock_response","version":1,"decision":"approved"}"""
        ))
        assertNull(UnlockMessageCodec.parseResponse(
            """{"type":"unlock_response","version":1,"requestId":"abc"}"""
        ))
        assertNull(UnlockMessageCodec.parseResponse(
            """{"type":"unlock_response","version":1,"requestId":"","decision":"approved"}"""
        ))
        assertNull(UnlockMessageCodec.parseResponse(""))
        assertNull(UnlockMessageCodec.parseResponse("garbage"))
    }

    @Test
    fun response_unknownFieldsAreIgnored() {
        val line = """{"type":"unlock_response","version":1,"requestId":"abc","decision":"denied","note":"later"}"""

        assertEquals(UnlockResponse.Denied("abc"), UnlockMessageCodec.parseResponse(line))
    }
}
