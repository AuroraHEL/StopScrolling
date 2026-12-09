package com.example.stopscrolling.friendrequest

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** US-24: the small JSON reader and writer of the unlock messages. */
class FlatJsonTest {

    @Test
    fun write_makesOneFlatObjectOnOneLine() {
        val json = FlatJson.write(linkedMapOf("a" to "x", "b" to 12, "c" to true))

        assertEquals("""{"a":"x","b":12,"c":true}""", json)
    }

    @Test
    fun write_escapesQuotesBackslashesAndControlCharacters() {
        val json = FlatJson.write(linkedMapOf("name" to "say \"hi\" \\ line1\nline2\ttab\u0001"))

        assertEquals("""{"name":"say \"hi\" \\ line1\nline2\ttab\u0001"}""", json)
        assertTrue('\n' !in json)
    }

    @Test
    fun read_returnsTextWholeNumbersBooleansAndNull() {
        val fields = FlatJson.read("""{"s":"abc","n":-42,"big":1700000000000,"t":true,"f":false,"z":null}""")

        assertEquals("abc", fields?.get("s"))
        assertEquals(-42L, fields?.get("n"))
        assertEquals(1_700_000_000_000L, fields?.get("big"))
        assertEquals(true, fields?.get("t"))
        assertEquals(false, fields?.get("f"))
        assertTrue(fields!!.containsKey("z"))
        assertNull(fields["z"])
    }

    @Test
    fun read_acceptsSpacesAroundTheParts() {
        val fields = FlatJson.read(" \n{ \"a\" : \"x\" , \"b\" : 1 }\t ")

        assertEquals(mapOf("a" to "x", "b" to 1L), fields)
    }

    @Test
    fun read_acceptsAnEmptyObject() {
        assertEquals(emptyMap<String, Any?>(), FlatJson.read("{}"))
    }

    @Test
    fun read_understandsAllEscapes() {
        val fields = FlatJson.read("""{"a":"q\" b\\ s\/ \b\f\n\r\t \u00e9 \u0041"}""")

        assertEquals("q\" b\\ s/ \b\u000C\n\r\t é A", fields?.get("a"))
    }

    @Test
    fun roundTrip_keepsDifficultText() {
        val texts = listOf(
            "",
            "Social Media",
            "quote \" and backslash \\",
            "two\nlines\r\nand\ttab",
            "émoji 😀 and 日本語",
            "control \u0000 \u001f"
        )

        for (text in texts) {
            val json = FlatJson.write(linkedMapOf("g" to text))
            assertEquals("text: $text", text, FlatJson.read(json)?.get("g"))
        }
    }

    @Test
    fun read_rejectsTextThatIsNotAnObject() {
        listOf("", "   ", "abc", "[]", "\"x\"", "12", "null", "true").forEach {
            assertNull("should be invalid: $it", FlatJson.read(it))
        }
    }

    @Test
    fun read_rejectsBrokenObjects() {
        listOf(
            "{",
            "}",
            """{"a"}""",
            """{"a":}""",
            """{"a":1,}""",
            """{"a":1 "b":2}""",
            """{a:1}""",
            """{'a':1}""",
            """{"a":"unterminated}""",
            """{"a":1}}""",
            """{"a":1} trailing""",
            """{"a":1}{"b":2}"""
        ).forEach {
            assertNull("should be invalid: $it", FlatJson.read(it))
        }
    }

    @Test
    fun read_rejectsNestedObjectsAndArrays() {
        assertNull(FlatJson.read("""{"a":{"b":1}}"""))
        assertNull(FlatJson.read("""{"a":[1,2]}"""))
    }

    @Test
    fun read_rejectsNumbersThatAreNotWholeNumbers() {
        listOf("1.5", "1e3", "1E3", "-", "01", "-01", "+1", ".5", "0x10").forEach {
            assertNull("should be invalid: $it", FlatJson.read("""{"n":$it}"""))
        }
    }

    @Test
    fun read_rejectsNumbersThatAreTooBigForALong() {
        assertNull(FlatJson.read("""{"n":99999999999999999999}"""))
    }

    @Test
    fun read_acceptsZeroAndNegativeZero() {
        assertEquals(0L, FlatJson.read("""{"n":0}""")?.get("n"))
        assertEquals(0L, FlatJson.read("""{"n":-0}""")?.get("n"))
    }

    @Test
    fun read_rejectsBadEscapesAndRawControlCharacters() {
        assertNull(FlatJson.read("""{"a":"bad \x escape"}"""))
        assertNull(FlatJson.read("""{"a":"short \u12"}"""))
        assertNull(FlatJson.read("""{"a":"not hex \u12zz"}"""))
        assertNull(FlatJson.read("{\"a\":\"raw\nnewline\"}"))
        assertNull(FlatJson.read("""{"a":"ends with backslash\"""))
    }

    @Test
    fun read_rejectsWordsThatAreNotTrueFalseOrNull() {
        listOf("tru", "True", "nul", "nulll", "falsey", "undefined").forEach {
            assertNull("should be invalid: $it", FlatJson.read("""{"v":$it}"""))
        }
    }

    @Test
    fun read_withTheSameKeyTwice_keepsTheLastValue() {
        assertEquals(2L, FlatJson.read("""{"a":1,"a":2}""")?.get("a"))
    }
}
