package com.cleanersms.blocklist

import java.util.Locale

/** A pasted list or file after parsing, before it's checked against the rules already stored. */
data class ParsedBlockList(
    /** Phone numbers (formatting removed) and sender IDs, in the order they appeared. Repeats are kept. */
    val entries: List<String>,
    /** Fields that weren't a phone number or a sender ID. */
    val invalid: Int,
)

/**
 * Reads a block list from plain text: one sender per line, or values separated by commas, semicolons
 * or tabs. Quoted CSV fields are supported (including doubled quotes inside them), and blank lines
 * and common header labels are ignored. Phone numbers may carry +, spaces, hyphens, parentheses or
 * dots; their formatting is stripped so the same number entered two ways parses the same.
 */
object BlockListParser {
    /** Alphanumeric sender IDs (DLT headers included) are short; anything longer isn't a sender. */
    private const val MAX_SENDER_ID_LENGTH = 32
    private const val MIN_PHONE_DIGITS = 3
    private const val MAX_PHONE_DIGITS = 15

    private val headerLabels = setOf(
        "number", "phone", "phone number", "phone_number", "mobile", "mobile number",
        "sender", "sender id", "sender_id", "senderid", "address", "blocked number", "blocked_number", "name",
    )

    fun parse(text: String): ParsedBlockList {
        val entries = ArrayList<String>()
        var invalid = 0
        for (field in fields(text)) {
            val trimmed = field.trim { it.isWhitespace() || it == '\u00A0' || it == '\uFEFF' }
            if (trimmed.isEmpty()) continue
            if (trimmed.lowercase(Locale.ROOT) in headerLabels) continue
            val cleaned = clean(trimmed)
            if (cleaned == null) invalid++ else entries += cleaned
        }
        return ParsedBlockList(entries, invalid)
    }

    /** The cleaned sender ID or phone number, or null when the field isn't one. */
    private fun clean(raw: String): String? {
        if (raw.any(Char::isLetter)) {
            if (raw.length > MAX_SENDER_ID_LENGTH) return null
            if (raw.any { !(it.isLetterOrDigit() || it == '-' || it == '_' || it == '.') }) return null
            return raw
        }
        val digits = StringBuilder()
        var plus = false
        for (ch in raw) {
            when {
                ch.isDigit() -> digits.append(ch)
                ch == '+' -> {
                    // A leading + (allowing an opening parenthesis before it) only, once, before the digits
                    if (plus || digits.isNotEmpty()) return null
                    plus = true
                }
                ch.isWhitespace() || ch == '-' || ch == '(' || ch == ')' || ch == '.' -> Unit
                else -> return null
            }
        }
        if (digits.length !in MIN_PHONE_DIGITS..MAX_PHONE_DIGITS) return null
        return if (plus) "+$digits" else digits.toString()
    }

    /** Splits on commas, semicolons, tabs and line breaks, keeping quoted fields whole. */
    private fun fields(text: String): List<String> {
        val source = text.removePrefix("\uFEFF")
        val out = ArrayList<String>()
        val field = StringBuilder()
        var inQuotes = false
        var quoted = false
        var i = 0
        fun flush() {
            out += field.toString()
            field.setLength(0)
            quoted = false
        }
        while (i < source.length) {
            val ch = source[i]
            if (inQuotes) {
                if (ch == '"') {
                    if (i + 1 < source.length && source[i + 1] == '"') {
                        field.append('"')
                        i += 2
                        continue
                    }
                    inQuotes = false
                } else {
                    field.append(ch)
                }
                i++
                continue
            }
            when {
                ch == '"' && field.isBlank() && !quoted -> {
                    field.setLength(0)
                    inQuotes = true
                    quoted = true
                }
                ch == ',' || ch == ';' || ch == '\t' || ch == '\n' || ch == '\r' -> flush()
                else -> field.append(ch)
            }
            i++
        }
        flush()
        return out
    }
}
