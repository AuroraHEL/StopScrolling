package com.example.stopscrolling.bluetooth

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.fail
import org.junit.Test
import java.io.ByteArrayInputStream

class LineFramingTest {

    private fun streamOf(text: String) = ByteArrayInputStream(text.toByteArray(Charsets.UTF_8))

    @Test
    fun `encode adds one new line at the end`() {
        assertEquals("hello\n", String(LineFraming.encode("hello"), Charsets.UTF_8))
    }

    @Test
    fun `encode removes the new lines inside the text`() {
        assertEquals("a b c\n", String(LineFraming.encode("a\nb\rc"), Charsets.UTF_8))
    }

    @Test
    fun `readLine returns the line without the new line`() {
        assertEquals("hello", LineFraming.readLine(streamOf("hello\n")))
    }

    @Test
    fun `readLine removes a carriage return at the end`() {
        assertEquals("hello", LineFraming.readLine(streamOf("hello\r\n")))
    }

    @Test
    fun `readLine reads only the first line`() {
        val input = streamOf("first\nsecond\n")

        assertEquals("first", LineFraming.readLine(input))
        assertEquals("second", LineFraming.readLine(input))
    }

    @Test
    fun `readLine returns an empty text for an empty line`() {
        assertEquals("", LineFraming.readLine(streamOf("\n")))
    }

    @Test
    fun `readLine returns null if the stream ends before the line is complete`() {
        assertNull(LineFraming.readLine(streamOf("")))
        assertNull(LineFraming.readLine(streamOf("no new line")))
    }

    @Test
    fun `readLine keeps accents and other letters`() {
        val text = "Ciao, è già l'ora"

        assertEquals(text, LineFraming.readLine(ByteArrayInputStream(LineFraming.encode(text))))
    }

    @Test
    fun `readLine refuses a line that is too long`() {
        val input = streamOf("a".repeat(11) + "\n")

        try {
            LineFraming.readLine(input, maxBytes = 10)
            fail("A line that is too long must be refused")
        } catch (expected: InvalidLineException) {
            // This is what we want
        }
    }

    @Test
    fun `readLine accepts a line that is exactly the maximum`() {
        val input = streamOf("a".repeat(10) + "\n")

        assertEquals("a".repeat(10), LineFraming.readLine(input, maxBytes = 10))
    }
}
