package com.example.stopscrolling.bluetooth

import java.io.ByteArrayOutputStream
import java.io.InputStream

/**
 * How a message travels on the Bluetooth connection: one line of UTF-8 text
 * that ends with a new line. The text itself is JSON, but this code does not care.
 */
object LineFraming {

    /** The bytes to send for [text]: one line that ends with a new line. */
    fun encode(text: String): ByteArray {
        // A new line inside the text would look like the end of the message
        val oneLine = text.replace('\r', ' ').replace('\n', ' ')
        return (oneLine + "\n").toByteArray(Charsets.UTF_8)
    }

    /**
     * Reads one line from [input] and removes the new line at the end.
     * It returns null if the stream ends before the line is complete.
     * It throws [InvalidLineException] if the line is longer than [maxBytes].
     */
    fun readLine(
        input: InputStream,
        maxBytes: Int = RfcommConfig.MAX_LINE_BYTES
    ): String? {
        val buffer = ByteArrayOutputStream()

        while (true) {
            val next = input.read()

            if (next == -1) return null
            if (next == '\n'.code) break

            if (buffer.size() >= maxBytes) {
                throw InvalidLineException("The line is longer than $maxBytes bytes")
            }
            buffer.write(next)
        }

        return buffer.toString(Charsets.UTF_8.name()).trimEnd('\r')
    }
}
