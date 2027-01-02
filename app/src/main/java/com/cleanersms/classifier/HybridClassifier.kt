package com.cleanersms.classifier

import android.content.Context
import com.cleanersms.MessageCategory
import java.util.zip.GZIPInputStream

/**
 * Mapping from smslens's 7 category labels onto the app's inbox categories. smslens is used
 * only for non-DLT/unknown senders in CategoryStorage; TRAI suffix/address rules and the
 * dedicated OTP extractor stay authoritative.
 *
 * - otp_security, banking_finance -> TRANSACTIONAL (OTPs have their own tab; banking alerts are transactions)
 * - personal                     -> PERSONAL
 * - orders_delivery              -> SERVICE (delivery/order updates are service messages)
 * - govt_utility                 -> GOVERNMENT
 * - promotional                  -> PROMOTIONAL
 * - spam_scam                    -> PROMOTIONAL (unsolicited offers/scams; the Suspected spam flag is separate)
 * - anything else                -> UNKNOWN (caller falls back to keyword inference)
 */
object SmsLensCategoryMapping {
    fun toMessageCategory(smsLensCategory: String): MessageCategory = when (smsLensCategory) {
        "otp_security", "banking_finance" -> MessageCategory.TRANSACTIONAL
        "personal" -> MessageCategory.PERSONAL
        "orders_delivery" -> MessageCategory.SERVICE
        "govt_utility" -> MessageCategory.GOVERNMENT
        "promotional" -> MessageCategory.PROMOTIONAL
        "spam_scam" -> MessageCategory.PROMOTIONAL
        else -> MessageCategory.UNKNOWN
    }
}

/** Fusion thresholds selected on the prototype's validation split (see REPORT.md). */
object HybridThresholds {
    const val BANK = 0.95
    const val PERSONAL = 0.90
    const val PROMOTIONAL = 0.60
    const val BASE = 0.30

    /**
     * Model-only flags are reserved for high-confidence unsolicited spam: a `spam_scam` smsLens
     * category needs 0.60 and `promotional` needs 0.85. Other categories (personal, service,
     * govt/utility, unknown) and any banking/transactional context never model-flag; only
     * deterministic rules may still flag those.
     */
    const val MODEL_SPAM_SCAM = 0.60
    const val MODEL_PROMOTIONAL = 0.85

    fun forContext(smsLensCategory: String, senderTrusted: Boolean, dltSuffix: String?): Double = when {
        dltSuffix == "T" || smsLensCategory == "banking_finance" ||
            (senderTrusted && dltSuffix in setOf("T", "S", "G")) -> BANK
        dltSuffix == "P" || smsLensCategory == "promotional" -> PROMOTIONAL
        smsLensCategory == "personal" -> PERSONAL
        else -> BASE
    }
}

/** Clear bank/transaction wording that must never be model-flagged on its own. */
private val TRANSACTIONAL_CUE = Regex(
    """(?iu)(?:\b(?:debited|credited|withdrawn|deposited)\b|\b(?:avl|available|closing|opening|account|a/c|acct)\s+bal(?:ance)?\b|\b(?:account|a/c|acct)\s+statement\b|\bmini\s+statement\b|\b(?:neft|imps|rtgs)\b|\b(?:payment|bill|minimum)\s+due\b|\bemi\b|\b(?:transaction|txn)\s+(?:id|ref|alert|receipt)\b|\b(?:a/c|account|acct)\s+(?:xx|x{2,}|\*{2,})\b)""",
)

data class HybridResult(
    val category: MessageCategory,
    val smsLensCategory: String,
    val priority: String?,
    val confidence: Double,
    val spamSuspected: Boolean,
    /** Hashed logistic-regression spam probability (0..1). */
    val score: Double,
    /** Rule reason codes, plus "model_spam" when the model crossed its context threshold. */
    val reasons: List<String>,
    val ruleSpam: Boolean,
    val otpDetected: Boolean,
    val otpShareRequest: Boolean,
    val senderTrusted: Boolean,
    val threshold: Double,
    val modelSpam: Boolean,
    val smsLens: SmsLensClassifier.Result,
    val rules: SmsRules.Result,
)

/** Pure, thread-safe hybrid classifier: smslens category + deterministic rules + hashed LR spam score. */
class HybridEngine(
    private val smsLens: SmsLensClassifier,
    private val hashed: HashedSpamModel,
) {
    fun classify(body: String, sender: String = ""): HybridResult {
        val sms = smsLens.classify(body, sender)
        val rules = SmsRules.analyze(body, sender)
        val score = hashed.probability(body)
        val threshold = HybridThresholds.forContext(sms.category, rules.senderTrusted, rules.dlt.suffix)
        // Fusion: rules always win (including OTP-share scams). Model-only flags are limited to
        // high-confidence unsolicited spam and never touch banking/transactional/trusted/OTP texts:
        // legitimate bank alerts must only be flagged by deterministic scam evidence (a phishing
        // link, OTP-share request, etc.), never by the hashed model's tone score.
        val transactionalContext = rules.senderTrusted ||
            rules.dlt.suffix in setOf("T", "S", "G") ||
            sms.category == "banking_finance" ||
            sms.category == "otp_security" ||
            rules.otpDetected ||
            rules.bankClaim ||
            TRANSACTIONAL_CUE.containsMatchIn(body)
        val modelThreshold = when (sms.category) {
            "spam_scam" -> maxOf(threshold, HybridThresholds.MODEL_SPAM_SCAM)
            "promotional" -> maxOf(threshold, HybridThresholds.MODEL_PROMOTIONAL)
            else -> Double.POSITIVE_INFINITY
        }
        val modelSpam = !rules.ruleSpam && !rules.otpDetected && !transactionalContext &&
            sms.category in setOf("spam_scam", "promotional") && score >= modelThreshold
        val spam = rules.ruleSpam || modelSpam
        val reasons = ArrayList<String>(rules.ruleReasons.size + 1)
        reasons.addAll(rules.ruleReasons)
        if (modelSpam) reasons.add("model_spam")
        return HybridResult(
            category = SmsLensCategoryMapping.toMessageCategory(sms.category),
            smsLensCategory = sms.category,
            priority = sms.priority,
            confidence = sms.confidence,
            spamSuspected = spam,
            score = score,
            reasons = reasons,
            ruleSpam = rules.ruleSpam,
            otpDetected = rules.otpDetected,
            otpShareRequest = rules.otpShareRequest,
            senderTrusted = rules.senderTrusted,
            threshold = threshold,
            modelSpam = modelSpam,
            smsLens = sms,
            rules = rules,
        )
    }
}

/**
 * Single Android entry point. Loads both bundled model assets lazily on first use and reuses
 * the immutable engine afterwards (thread-safe, no network, no main-thread work of its own —
 * call from a background dispatcher). Output is only a suggestion: nothing is deleted or blocked.
 */
object HybridClassifier {
    private const val SMSLENS_ASSET = "classifier/smslens_model.json"
    private const val HASHED_ASSET = "classifier/hashed_int8.json.gz"
    // Android's asset packaging expands .gz assets and drops the suffix, so the APK usually
    // contains hashed_int8.json while the source asset stays gzipped. Support both.
    private const val HASHED_PLAIN_ASSET = "classifier/hashed_int8.json"

    @Volatile private var engine: HybridEngine? = null

    private fun readHashedJson(context: Context): String {
        val assets = context.applicationContext.assets
        runCatching {
            assets.open(HASHED_PLAIN_ASSET).use { it.readBytes().toString(Charsets.UTF_8) }
        }.getOrNull()?.let { return it }
        return GZIPInputStream(assets.open(HASHED_ASSET)).use { it.readBytes().toString(Charsets.UTF_8) }
    }

    fun engine(context: Context): HybridEngine {
        engine?.let { return it }
        synchronized(this) {
            engine?.let { return it }
            val app = context.applicationContext
            val smsLensJson = app.assets.open(SMSLENS_ASSET).use { it.readBytes().toString(Charsets.UTF_8) }
            val hashedJson = readHashedJson(app)
            val created = HybridEngine(
                SmsLensClassifier(SmsLensModel.parse(smsLensJson)),
                HashedSpamModel.parse(hashedJson),
            )
            engine = created
            return created
        }
    }

    fun classify(context: Context, body: String, sender: String = ""): HybridResult =
        engine(context).classify(body, sender)

    fun suggestedCategory(context: Context, body: String, sender: String): MessageCategory =
        classify(context, body, sender).category
}
