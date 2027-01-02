package com.cleanersms.classifier

import android.content.Context
import java.security.MessageDigest

/**
 * Local "Looks fine" feedback: a dismissed fingerprint is remembered per sender address in
 * SharedPreferences (no network, no server). A fingerprint is a short hash of sender + body, so
 * dismissing the flag hides it for that message/conversation while a new, different message
 * from the same sender can still be flagged.
 */
class SpamFeedback(
    private val read: (String) -> Set<String>,
    private val write: (String, Set<String>) -> Unit,
) {
    fun isDismissed(address: String, fingerprint: String): Boolean =
        fingerprint in read(keyFor(address))

    fun dismiss(address: String, fingerprint: String) {
        val stored = LinkedHashSet(read(keyFor(address)))
        stored.add(fingerprint)
        while (stored.size > MAX_PER_ADDRESS) {
            val iterator = stored.iterator()
            iterator.next()
            iterator.remove()
        }
        write(keyFor(address), stored)
    }

    fun clear(address: String) = write(keyFor(address), emptySet())

    companion object {
        const val MAX_PER_ADDRESS = 32
        private const val PREF_NAME = "spam_feedback"

        fun keyFor(address: String): String = "dismissed:" + address.trim()

        /** Stable 32-hex-character fingerprint of sender + body. */
        fun fingerprint(address: String, body: String): String {
            val digest = MessageDigest.getInstance("SHA-256")
                .digest((address.trim() + "\n" + body).toByteArray(Charsets.UTF_8))
            val out = StringBuilder(32)
            for (i in 0 until 16) {
                val value = digest[i].toInt() and 0xff
                out.append(HEX[value ushr 4]).append(HEX[value and 0x0f])
            }
            return out.toString()
        }

        fun from(context: Context): SpamFeedback {
            val prefs = context.applicationContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            return SpamFeedback(
                read = { key -> prefs.getStringSet(key, emptySet()).orEmpty().toSet() },
                write = { key, values -> prefs.edit().putStringSet(key, values).apply() },
            )
        }

        private const val HEX = "0123456789abcdef"
    }
}
