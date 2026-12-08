package com.example.stopscrolling.friendrequest

/*
 * A very small JSON reader and writer for the messages of the Bluetooth unlock flow (US-24).
 *
 * A message is one flat JSON object: only text, whole numbers, true, false and null.
 * Nested objects and arrays are not valid messages. We do not use android.org.json here,
 * because it does not work in plain unit tests, and a library is too much for this format.
 *
 * Reading returns null when the text is not a valid flat object: the caller never has to
 * catch an exception, so a broken message from the other phone cannot crash the app.
 */
internal object FlatJson {

    /* Writes [fields] as one JSON object on one line. Text is escaped. */
    fun write(fields: Map<String, Any>): String {
        val builder = StringBuilder("{")
        var first = true

        for ((key, value) in fields) {
            if (!first) builder.append(',')
            first = false

            appendString(builder, key)
            builder.append(':')

            when (value) {
                is String -> appendString(builder, value)
                is Int, is Long -> builder.append(value.toString())
                is Boolean -> builder.append(value.toString())
                else -> throw IllegalArgumentException("Type not supported: ${value::class}")
            }
        }

        return builder.append('}').toString()
    }

    /*
     * Reads one flat JSON object. Values are String, Long, Boolean or null.
     * Returns null if the text is not a valid flat object (or has text after the object).
     */
    fun read(text: String): Map<String, Any?>? {
        val reader = Reader(text)
        return try {
            reader.readObject()
        } catch (_: InvalidJson) {
            null
        }
    }

    private fun appendString(builder: StringBuilder, value: String) {
        builder.append('"')
        for (char in value) {
            when {
                char == '"' -> builder.append("\\\"")
                char == '\\' -> builder.append("\\\\")
                char == '\n' -> builder.append("\\n")
                char == '\r' -> builder.append("\\r")
                char == '\t' -> builder.append("\\t")
                char < ' ' -> builder.append("\\u").append(char.code.toString(16).padStart(4, '0'))
                else -> builder.append(char)
            }
        }
        builder.append('"')
    }

    private class InvalidJson : Exception()

    private class Reader(private val text: String) {
        private var position = 0

        fun readObject(): Map<String, Any?> {
            skipSpaces()
            expect('{')

            val result = LinkedHashMap<String, Any?>()
            skipSpaces()

            if (peek() == '}') {
                position++
            } else {
                while (true) {
                    skipSpaces()
                    val key = readString()
                    skipSpaces()
                    expect(':')
                    skipSpaces()
                    result[key] = readValue()
                    skipSpaces()

                    when (next()) {
                        ',' -> continue
                        '}' -> break
                        else -> throw InvalidJson()
                    }
                }
            }

            skipSpaces()
            // Nothing is allowed after the object
            if (position != text.length) throw InvalidJson()
            return result
        }

        private fun readValue(): Any? {
            return when (val char = peek()) {
                '"' -> readString()
                't' -> readWord("true", true)
                'f' -> readWord("false", false)
                'n' -> readWord("null", null)
                else -> if (char == '-' || char in '0'..'9') readInteger() else throw InvalidJson()
            }
        }

        private fun readWord(word: String, value: Any?): Any? {
            if (!text.startsWith(word, position)) throw InvalidJson()
            position += word.length
            return value
        }

        // Only whole numbers: our messages never need a decimal number
        private fun readInteger(): Long {
            val start = position
            if (peek() == '-') position++

            val digitsStart = position
            while (position < text.length && text[position] in '0'..'9') position++
            if (position == digitsStart) throw InvalidJson()

            // A leading zero is not valid JSON ("012"), except the number 0 itself
            if (text[digitsStart] == '0' && position - digitsStart > 1) throw InvalidJson()

            // A decimal part or an exponent is not a whole number
            if (position < text.length && text[position] in ".eE") throw InvalidJson()

            return text.substring(start, position).toLongOrNull() ?: throw InvalidJson()
        }

        private fun readString(): String {
            expect('"')
            val builder = StringBuilder()

            while (true) {
                if (position >= text.length) throw InvalidJson()

                val char = text[position++]
                when {
                    char == '"' -> return builder.toString()
                    char == '\\' -> builder.append(readEscape())
                    // A control character must be escaped inside a text
                    char < ' ' -> throw InvalidJson()
                    else -> builder.append(char)
                }
            }
        }

        private fun readEscape(): Char {
            if (position >= text.length) throw InvalidJson()

            return when (text[position++]) {
                '"' -> '"'
                '\\' -> '\\'
                '/' -> '/'
                'b' -> '\b'
                'f' -> '\u000C'
                'n' -> '\n'
                'r' -> '\r'
                't' -> '\t'
                'u' -> readUnicode()
                else -> throw InvalidJson()
            }
        }

        private fun readUnicode(): Char {
            if (position + 4 > text.length) throw InvalidJson()

            val hex = text.substring(position, position + 4)
            if (!hex.all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }) throw InvalidJson()

            position += 4
            return hex.toInt(16).toChar()
        }

        private fun skipSpaces() {
            while (position < text.length && text[position] in " \t\r\n") position++
        }

        private fun peek(): Char {
            if (position >= text.length) throw InvalidJson()
            return text[position]
        }

        private fun next(): Char {
            val char = peek()
            position++
            return char
        }

        private fun expect(expected: Char) {
            if (next() != expected) throw InvalidJson()
        }
    }
}
