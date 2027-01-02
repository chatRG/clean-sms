package com.cleanersms.classifier

import android.content.Context
import android.provider.Telephony
import com.cleanersms.Message
import com.cleanersms.MessageCategory
import java.util.LinkedHashMap

/** Cached classifier output for one sender+body fingerprint. */
data class SpamEvaluation(
    val suspected: Boolean,
    val score: Double,
    val reasons: List<String>,
    val category: MessageCategory,
)

/** A non-destructive warning the UI shows inline on one specific received message. */
data class SpamWarning(
    val messageId: Long,
    val address: String,
    val fingerprint: String,
    val score: Double,
    val reasons: List<String>,
)

/** Small thread-safe LRU cache so repeated inbox/thread frames never re-run inference. */
class SpamCache(private val maxEntries: Int = 512) {
    private val map = object : LinkedHashMap<String, SpamEvaluation>(maxEntries.coerceAtLeast(1), 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, SpamEvaluation>?): Boolean =
            size > maxEntries
    }

    @Synchronized
    fun get(key: String): SpamEvaluation? = map[key]

    @Synchronized
    fun put(key: String, value: SpamEvaluation) {
        map[key] = value
    }

    @Synchronized
    fun clear() = map.clear()

    @Synchronized
    fun size(): Int = map.size
}

/**
 * Local hybrid spam suggestion. Never deletes, hides, moves, blocks or modifies a message:
 * it only answers "is this likely spam?" and lets the user dismiss the flag locally.
 */
object SuspectedSpam {
    // Long bank/OTP threads can have hundreds of distinct messages; keep enough evaluations so
    // reopening or scrolling a thread stays cheap.
    private val cache = SpamCache(2048)

    @Volatile
    private var feedback: SpamFeedback? = null

    private fun feedback(context: Context): SpamFeedback =
        feedback ?: synchronized(this) {
            feedback ?: SpamFeedback.from(context).also { feedback = it }
        }

    /**
     * Classify once per sender+body hash. Returns null when the bundled models cannot be read
     * or the body is blank, so callers degrade to the existing rules-only behaviour.
     */
    fun evaluate(context: Context, address: String, body: String): SpamEvaluation? {
        if (body.isBlank()) return null
        val key = SpamFeedback.fingerprint(address, body)
        cache.get(key)?.let { return it }
        val result = runCatching { HybridClassifier.classify(context, body, address) }.getOrNull() ?: return null
        val evaluation = SpamEvaluation(result.spamSuspected, result.score, result.reasons, result.category)
        cache.put(key, evaluation)
        return evaluation
    }

    fun suggestedCategory(context: Context, address: String, body: String): MessageCategory? =
        evaluate(context, address, body)?.category

    /**
     * Every received (INBOX, non-blank) message in [messages] that is suspected spam and has not
     * been dismissed, keyed by message id. Each message is evaluated on its own so a long
     * conversation only marks the actual flagged message(s), never the whole sender/thread.
     * Call from a background dispatcher: results are cached by sender+body fingerprint.
     */
    fun warningsFor(context: Context, messages: List<Message>): Map<Long, SpamWarning> {
        val fb = feedback(context)
        val warnings = LinkedHashMap<Long, SpamWarning>()
        for (message in messages) {
            if (message.type != Telephony.Sms.MESSAGE_TYPE_INBOX || message.body.isBlank()) continue
            val evaluation = evaluate(context, message.address, message.body) ?: continue
            if (!evaluation.suspected) continue
            val fingerprint = SpamFeedback.fingerprint(message.address, message.body)
            if (fb.isDismissed(message.address, fingerprint)) continue
            warnings[message.id] = SpamWarning(
                messageId = message.id,
                address = message.address,
                fingerprint = fingerprint,
                score = evaluation.score,
                reasons = evaluation.reasons,
            )
        }
        return warnings
    }

    /** Warm the cache when a new SMS is stored (called on a background dispatcher). */
    fun prefetch(context: Context, address: String, body: String) {
        runCatching { evaluate(context, address, body) }
    }

    fun dismiss(context: Context, warning: SpamWarning) {
        feedback(context).dismiss(warning.address, warning.fingerprint)
    }

    fun dismiss(context: Context, address: String, body: String) {
        feedback(context).dismiss(address, SpamFeedback.fingerprint(address, body))
    }

    fun clearCacheForTests() = cache.clear()
}
