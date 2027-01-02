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

/** A non-destructive warning the UI can show for the latest received message of a thread. */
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
    private val cache = SpamCache(512)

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

    fun isSuspected(context: Context, address: String, body: String): Boolean {
        val evaluation = evaluate(context, address, body) ?: return false
        if (!evaluation.suspected) return false
        val fingerprint = SpamFeedback.fingerprint(address, body)
        return !feedback(context).isDismissed(address, fingerprint)
    }

    /** Latest received message that would raise the thread banner, unless dismissed. */
    fun warningFor(context: Context, messages: List<Message>): SpamWarning? {
        val latest = messages.lastOrNull {
            it.type == Telephony.Sms.MESSAGE_TYPE_INBOX && it.body.isNotBlank()
        } ?: return null
        val evaluation = evaluate(context, latest.address, latest.body) ?: return null
        if (!evaluation.suspected) return null
        val fingerprint = SpamFeedback.fingerprint(latest.address, latest.body)
        if (feedback(context).isDismissed(latest.address, fingerprint)) return null
        return SpamWarning(
            messageId = latest.id,
            address = latest.address,
            fingerprint = fingerprint,
            score = evaluation.score,
            reasons = evaluation.reasons,
        )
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
