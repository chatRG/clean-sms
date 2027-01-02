package com.cleanersms.classifier

/**
 * Small dependency-free JSON reader for the bundled classifier assets. The Android org.json
 * classes are stubs in plain JVM unit tests, so the classifier keeps its own parser.
 */
internal object MiniJson {
    fun parse(text: String): Any? {
        val parser = Parser(text)
        val value = parser.readValue()
        parser.skipWhitespace()
        if (!parser.atEnd()) throw IllegalArgumentException("Trailing JSON content")
        return value
    }

    @Suppress("UNCHECKED_CAST")
    fun obj(value: Any?): Map<String, Any?> = value as? Map<String, Any?>
        ?: throw IllegalArgumentException("Expected JSON object")

    private class Parser(private val text: String) {
        private var index = 0

        fun atEnd(): Boolean = index >= text.length

        fun skipWhitespace() {
            while (index < text.length && text[index].let { it == ' ' || it == '\n' || it == '\r' || it == '\t' }) index++
        }

        fun readValue(): Any? {
            skipWhitespace()
            if (index >= text.length) throw IllegalArgumentException("Unexpected end of JSON")
            return when (val c = text[index]) {
                '{' -> readObject()
                '[' -> readArray()
                '"' -> readString()
                't' -> readLiteral("true", true)
                'f' -> readLiteral("false", false)
                'n' -> readLiteral("null", null)
                else -> if (c == '-' || c in '0'..'9') readNumber() else throw IllegalArgumentException("Unexpected JSON character")
            }
        }

        private fun readLiteral(literal: String, value: Any?): Any? {
            if (!text.startsWith(literal, index)) throw IllegalArgumentException("Invalid JSON literal")
            index += literal.length
            return value
        }

        private fun readNumber(): Double {
            val start = index
            if (text[index] == '-') index++
            while (index < text.length && text[index] in '0'..'9') index++
            if (index < text.length && text[index] == '.') {
                index++
                while (index < text.length && text[index] in '0'..'9') index++
            }
            if (index < text.length && (text[index] == 'e' || text[index] == 'E')) {
                index++
                if (index < text.length && (text[index] == '+' || text[index] == '-')) index++
                while (index < text.length && text[index] in '0'..'9') index++
            }
            return text.substring(start, index).toDouble()
        }

        private fun readString(): String {
            if (text[index] != '"') throw IllegalArgumentException("Expected JSON string")
            index++
            val out = StringBuilder()
            while (index < text.length) {
                val c = text[index++]
                when {
                    c == '"' -> return out.toString()
                    c == '\\' -> {
                        if (index >= text.length) throw IllegalArgumentException("Bad escape")
                        when (val e = text[index++]) {
                            '"' -> out.append('"')
                            '\\' -> out.append('\\')
                            '/' -> out.append('/')
                            'b' -> out.append('\b')
                            'f' -> out.append('\u000C')
                            'n' -> out.append('\n')
                            'r' -> out.append('\r')
                            't' -> out.append('\t')
                            'u' -> {
                                if (index + 4 > text.length) throw IllegalArgumentException("Bad unicode escape")
                                out.append(text.substring(index, index + 4).toInt(16).toChar())
                                index += 4
                            }
                            else -> throw IllegalArgumentException("Unknown escape $e")
                        }
                    }
                    else -> out.append(c)
                }
            }
            throw IllegalArgumentException("Unterminated JSON string")
        }

        private fun readArray(): List<Any?> {
            index++ // [
            val out = ArrayList<Any?>()
            skipWhitespace()
            if (index < text.length && text[index] == ']') {
                index++
                return out
            }
            while (true) {
                out.add(readValue())
                skipWhitespace()
                if (index >= text.length) throw IllegalArgumentException("Unterminated JSON array")
                when (text[index++]) {
                    ',' -> continue
                    ']' -> return out
                    else -> throw IllegalArgumentException("Expected , or ]")
                }
            }
        }

        private fun readObject(): Map<String, Any?> {
            index++ // {
            val out = LinkedHashMap<String, Any?>()
            skipWhitespace()
            if (index < text.length && text[index] == '}') {
                index++
                return out
            }
            while (true) {
                skipWhitespace()
                val key = readString()
                skipWhitespace()
                if (index >= text.length || text[index] != ':') throw IllegalArgumentException("Expected :")
                index++
                out[key] = readValue()
                skipWhitespace()
                if (index >= text.length) throw IllegalArgumentException("Unterminated JSON object")
                when (text[index++]) {
                    ',' -> continue
                    '}' -> return out
                    else -> throw IllegalArgumentException("Expected , or }")
                }
            }
        }
    }
}

internal fun Map<String, Any?>.string(key: String): String =
    this[key] as? String ?: throw IllegalArgumentException("Missing string $key")

internal fun Map<String, Any?>.double(key: String): Double =
    (this[key] as? Number)?.toDouble() ?: throw IllegalArgumentException("Missing number $key")

internal fun Map<String, Any?>.int(key: String): Int = double(key).toInt()

internal fun Map<String, Any?>.stringList(key: String): List<String> =
    (this[key] as? List<*>)?.map { it as? String ?: throw IllegalArgumentException("Expected string in $key") }
        ?: throw IllegalArgumentException("Missing array $key")

internal fun Map<String, Any?>.doubleList(key: String): DoubleArray =
    (this[key] as? List<*>)?.map { (it as? Number)?.toDouble() ?: throw IllegalArgumentException("Expected number in $key") }
        ?.toDoubleArray() ?: throw IllegalArgumentException("Missing array $key")
