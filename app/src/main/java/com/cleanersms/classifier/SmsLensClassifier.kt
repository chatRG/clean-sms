package com.cleanersms.classifier

import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Kotlin port of the smslens 1.1.0 runtime (src/classifier.js): sender parsing, masking,
 * 40 structural features and the int8 linear model over word/char n-gram TF-IDF features.
 * The model data lives in assets/classifier/smslens_model.json (MIT licence alongside it).
 */
class SmsLensClassifier(private val model: SmsLensModel) {

    data class SenderInfo(val kind: String, val suffix: String)

    data class Result(
        val category: String,
        val priority: String?,
        val confidence: Double,
        val isUncertain: Boolean,
        val secondaryCategory: String?,
        val secondaryConfidence: Double?,
        val scores: Map<String, Double>,
        val masked: String,
        val signals: List<String>,
    )

    private val wIds = HashMap<String, Int>(model.wVocab.size * 2)
    private val cIds = HashMap<String, Int>(model.cVocab.size * 2)
    private val nWord = model.wVocab.size
    private val nChar = model.cVocab.size
    private val nClasses = model.categories.size
    private val nCols = model.nCols

    init {
        model.wVocab.forEachIndexed { index, token -> wIds[token] = index }
        model.cVocab.forEachIndexed { index, token -> cIds[token] = index }
        require(model.wIdf.size == nWord) { "w_idf length mismatch" }
        require(model.cIdf.size == nChar) { "c_idf length mismatch" }
        require(nCols == nWord + nChar + model.featNames.size) { "n_cols mismatch" }
    }

    fun classify(body: String, sender: String = ""): Result {
        val masked = maskSms(body)
        val lowerMasked = masked.lowercase()
        val wVec = tfidfWord(lowerMasked)
        val cVec = tfidfCharWb(lowerMasked)
        val feats = extractFeatures(body, sender)

        val logits = DoubleArray(nClasses)
        val cOffset = nWord
        val fOffset = nWord + nChar
        for (cls in 0 until nClasses) {
            val rowStart = cls * nCols
            var sum = 0.0
            for ((index, value) in wVec) sum += value * model.weights[rowStart + index]
            for ((index, value) in cVec) sum += value * model.weights[rowStart + cOffset + index]
            for (i in feats.indices) {
                if (feats[i] != 0.0) {
                    sum += feats[i] * model.featScale * model.weights[rowStart + fOffset + i]
                }
            }
            logits[cls] = sum * model.scales[cls] + model.bias[cls]
        }

        var maxLogit = Double.NEGATIVE_INFINITY
        for (value in logits) if (value > maxLogit) maxLogit = value
        val probs = DoubleArray(nClasses) { exp(logits[it] - maxLogit) }
        var expSum = 0.0
        for (value in probs) expSum += value

        var bestIdx = 0
        var secondIdx = -1
        for (i in 0 until nClasses) {
            probs[i] /= expSum
            if (probs[i] > probs[bestIdx]) {
                secondIdx = bestIdx
                bestIdx = i
            } else if (i != bestIdx && (secondIdx == -1 || probs[i] > probs[secondIdx])) {
                secondIdx = i
            }
        }

        val category = model.categories[bestIdx]
        val confidence = probs[bestIdx]
        val hasSecondary = secondIdx != -1 && probs[secondIdx] >= SECONDARY_THRESHOLD
        val scores = LinkedHashMap<String, Double>(nClasses)
        for (i in 0 until nClasses) scores[model.categories[i]] = probs[i]

        val signals = ArrayList<String>()
        val sp = parseSender(sender)
        when {
            sp.kind == "dlt_num_promo" -> signals.add("TRAI Numeric Promo")
            sp.suffix != "NONE" -> signals.add("TRAI -${sp.suffix}")
            sp.kind == "phone" -> signals.add("Phone Sender")
            sp.kind == "shortcode" -> signals.add("Short Code")
            sp.kind == "alnum" -> signals.add("Brand Sender")
            sp.kind == "dlt_legacy" -> signals.add("DLT Header")
        }
        for ((index, label) in SIGNAL_FEATURES) {
            if (feats[index] > 0.0) signals.add(label)
        }

        return Result(
            category = category,
            priority = model.priority[category],
            confidence = confidence,
            isUncertain = confidence < UNCERTAIN_THRESHOLD,
            secondaryCategory = if (hasSecondary) model.categories[secondIdx] else null,
            secondaryConfidence = if (hasSecondary) probs[secondIdx] else null,
            scores = scores,
            masked = masked,
            signals = signals,
        )
    }

    private fun tfidfWord(lowerMasked: String): List<Pair<Int, Double>> {
        val tokens = RE_WORD_TOKEN.findAll(lowerMasked).map { it.value }.toList()
        val counts = HashMap<Int, Int>()
        for (i in tokens.indices) {
            val t1 = tokens[i]
            wIds[t1]?.let { counts[it] = (counts[it] ?: 0) + 1 }
            if (i + 1 < tokens.size) {
                wIds["$t1 ${tokens[i + 1]}"]?.let { counts[it] = (counts[it] ?: 0) + 1 }
            }
        }
        return normalizeTfidf(counts, model.wIdf)
    }

    private fun tfidfCharWb(lowerMasked: String): List<Pair<Int, Double>> {
        val words = RE_CHAR_WB_SPLIT.findAll(lowerMasked).map { it.value }
        val counts = HashMap<Int, Int>()
        for (word in words) {
            val padded = " $word "
            val length = padded.length
            for (n in 3..5) {
                if (length < n) break
                for (i in 0..(length - n)) {
                    cIds[padded.substring(i, i + n)]?.let { counts[it] = (counts[it] ?: 0) + 1 }
                }
            }
        }
        return normalizeTfidf(counts, model.cIdf)
    }

    private fun normalizeTfidf(counts: Map<Int, Int>, idf: DoubleArray): List<Pair<Int, Double>> {
        val out = ArrayList<Pair<Int, Double>>(counts.size)
        var normSq = 0.0
        for ((index, tf) in counts) {
            val value = (1.0 + ln(tf.toDouble())) * idf[index]
            out.add(index to value)
            normSq += value * value
        }
        if (normSq > 0.0) {
            val inv = 1.0 / sqrt(normSq)
            for (i in out.indices) out[i] = out[i].first to out[i].second * inv
        }
        return out
    }

    fun parseSender(sender: String = ""): SenderInfo {
        val s = sender.trim()
        if (s.isEmpty()) return SenderInfo("missing", "NONE")
        RE_TRAI_NUM_PROMO.matchEntire(s)?.let { match ->
            val suffix = match.groupValues[1]
            return SenderInfo("dlt_num_promo", if (suffix.isEmpty()) "NONE" else suffix)
        }
        RE_TRAI_SUFFIX.matchEntire(s)?.let { match ->
            return SenderInfo("dlt_suffix", match.groupValues[1])
        }
        if (RE_TRAI_LEGACY.matchEntire(s) != null) return SenderInfo("dlt_legacy", "NONE")
        val compact = s.replace(RE_SENDER_COMPACT, "")
        if (RE_PHONE_SENDER.matchEntire(compact) != null) return SenderInfo("phone", "NONE")
        if (RE_SHORT_CODE.matchEntire(compact) != null) return SenderInfo("shortcode", "NONE")
        if (RE_ALNUM_BRAND.matchEntire(s) != null) return SenderInfo("alnum", "NONE")
        return SenderInfo("other", "NONE")
    }

    fun maskSms(body: String = ""): String {
        var t = body.trim()
        t = RE_URL.replace(t, " __URL__ ")
        t = RE_EMAIL.replace(t, " __EMAIL__ ")
        t = RE_UPI_REF.replace(t, " __UPI_REF__ ")
        t = RE_UPI_ID.replace(t, " __UPI_ID__ ")
        t = RE_AMOUNT.replace(t, " __AMOUNT__ ")
        t = RE_ACCT.replace(t, " __ACCT__ ")
        t = RE_DATE.replace(t, " __DATE__ ")
        t = RE_TIME.replace(t, " __TIME__ ")
        t = RE_PHONE_BODY.replace(t, " __PHONE__ ")
        t = RE_ID_TOKEN.replace(t, " __ID__ ")
        t = RE_CODE.replace(t, " __CODE__ ")
        t = RE_NUM.replace(t, " __NUM__ ")
        return t.replace(RE_WHITESPACE, " ").trim()
    }

    fun extractFeatures(body: String = "", sender: String = ""): DoubleArray {
        val raw = body
        val sp = parseSender(sender)
        val length = raw.length
        val trimmed = raw.trim()
        val wordCount = if (trimmed.isNotEmpty()) trimmed.split(RE_WHITESPACE).size else 0
        var alphaChars = 0
        var upperChars = 0
        var digitChars = 0
        var exclamCount = 0
        var newlineCount = 0
        for (ch in raw) {
            when (ch) {
                '!' -> exclamCount++
                '\n' -> newlineCount++
            }
            when {
                ch in '0'..'9' -> digitChars++
                ch in 'A'..'Z' -> {
                    alphaChars++
                    upperChars++
                }
                ch in 'a'..'z' -> alphaChars++
            }
        }

        val hasUrl = RE_URL.containsMatchIn(raw)
        val hasCode = RE_CODE.containsMatchIn(raw)
        val hasOtp = RE_OTP_PHRASE.containsMatchIn(raw)
        val hasDns = RE_DO_NOT_SHARE.containsMatchIn(raw)
        val isAdv = RE_ADVISORY_CUE.containsMatchIn(raw)
        val hasScamUrg = RE_SCAM_URGENCY.containsMatchIn(raw)
        val isPhoneSender = sp.kind == "phone"
        val hasOtpAndCode = hasOtp && hasCode && !isAdv
        val phoneScam = isPhoneSender && (hasUrl || hasScamUrg)
        val hasCurr = raw.contains('₹') || raw.contains('$') || raw.contains('£') || raw.contains('€') ||
            RE_CURRENCY_CUE.containsMatchIn(raw)

        fun flag(value: Boolean) = if (value) 1.0 else 0.0

        return doubleArrayOf(
            flag(sp.suffix == "S"),
            flag(sp.suffix == "T"),
            flag(sp.suffix == "P"),
            flag(sp.suffix == "G"),
            flag(sp.kind == "dlt_legacy"),
            flag(isPhoneSender),
            flag(sp.kind == "shortcode"),
            flag(sp.kind == "missing"),
            flag(sp.kind == "alnum"),
            flag(RE_AMOUNT.containsMatchIn(raw)),
            flag(RE_ACCT.containsMatchIn(raw)),
            flag(RE_UPI_REF.containsMatchIn(raw) || RE_UPI_ID.containsMatchIn(raw) || RE_UPI_WORD.containsMatchIn(raw)),
            flag(hasUrl),
            flag(RE_PHONE_BODY.containsMatchIn(raw)),
            flag(hasCode),
            flag(RE_DATE.containsMatchIn(raw)),
            flag(RE_TIME.containsMatchIn(raw)),
            flag(RE_PERCENT.containsMatchIn(raw)),
            flag(hasCurr),
            min(length / 500.0, 1.0),
            min(wordCount / 80.0, 1.0),
            if (alphaChars > 0) upperChars.toDouble() / alphaChars else 0.0,
            if (length > 0) digitChars.toDouble() / length else 0.0,
            min(exclamCount / 3.0, 1.0),
            flag(raw.contains('?')),
            flag(RE_DEVANAGARI.containsMatchIn(raw)),
            flag(hasEmoji(raw)),
            min(newlineCount / 6.0, 1.0),
            flag(hasOtp),
            flag(hasDns),
            flag(RE_DEBIT_CREDIT.containsMatchIn(raw)),
            flag(RE_PROMO_CTA.containsMatchIn(raw)),
            flag(hasOtpAndCode),
            flag(isAdv),
            flag(phoneScam),
            flag(sp.kind == "dlt_num_promo"),
            flag(hasScamUrg),
            flag(!isPhoneSender && RE_GOVT_UTILITY.containsMatchIn(raw)),
            flag(RE_ACTIVE_FINANCE.containsMatchIn(raw)),
            flag(RE_INDIC_REGIONAL.containsMatchIn(raw)),
        )
    }

    private fun hasEmoji(raw: String): Boolean {
        var i = 0
        while (i < raw.length) {
            val cp = raw.codePointAt(i)
            if ((cp in 0x1F300..0x1FAFF) || (cp in 0x2600..0x27BF)) return true
            i += Character.charCount(cp)
        }
        return false
    }

    private companion object {
        const val UNCERTAIN_THRESHOLD = 0.6
        const val SECONDARY_THRESHOLD = 0.2

        val SIGNAL_FEATURES = listOf(
            9 to "Amount",
            10 to "Account/Card",
            11 to "UPI",
            12 to "URL",
            14 to "4–8 Digit Code",
            25 to "Devanagari",
            39 to "Regional Indic Script",
            32 to "OTP + Code",
            33 to "Fraud Advisory",
            34 to "Phone Scam Cue",
            36 to "Scam/Gambling Cue",
            37 to "Govt/Utility Cue",
            38 to "Active Finance Cue",
            30 to "Bank/Txn Cue",
            31 to "Promo CTA",
        )

        val RE_TRAI_NUM_PROMO = Regex("""[A-Z]{2}-\d{5,8}(?:-([STPG]))?""")
        val RE_TRAI_SUFFIX = Regex("""[A-Z]{2}-[A-Za-z0-9]{3,12}-([STPG])""")
        val RE_TRAI_LEGACY = Regex("""[A-Z]{2}-[A-Za-z0-9]{3,12}""")
        val RE_PHONE_SENDER = Regex("""\+?\d{10,15}""")
        val RE_SHORT_CODE = Regex("""\d{3,9}""")
        val RE_ALNUM_BRAND = Regex("""(?=.*[A-Za-z])[A-Za-z0-9 ._&-]{2,20}""")
        val RE_SENDER_COMPACT = Regex("""[\s\-()]""")

        val RE_URL = Regex(
            """(?:https?://\S+|www\.\S+|\b[a-z0-9-]+\.onelink\.me/\S+|\b(?:bit\.ly|tinyurl\.com|t\.ly|wa\.me|amzn\.to|fkrt\.it|goo\.gl|tiny\.cc|rb\.gy|cutt\.ly|shorturl\.at)/\S+)""",
            RegexOption.IGNORE_CASE,
        )
        val RE_EMAIL = Regex("""\b[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}\b""")
        val RE_UPI_REF = Regex("""\bUPI/(?:P2M|P2P|P2A|CR|DR)/\d+\b""", RegexOption.IGNORE_CASE)
        val RE_UPI_ID = Regex("""\b[A-Za-z0-9._-]{2,}@[a-zA-Z]{2,15}\b""")
        val RE_AMOUNT = Regex(
            """(?:(?:₹|\x24|£|€|\b(?:Rs\.?|INR|USD|GBP|EUR|AED|SGD|AUD|CAD))\s*[\d,]+(?:\.\d{1,2})?|\b[\d,]+(?:\.\d{1,2})?\s*(?:INR|Rs\.?|rupees|USD|GBP|EUR|AED|SGD|AUD|CAD|dollars|pounds|euros)\b)""",
            RegexOption.IGNORE_CASE,
        )
        val RE_ACCT = Regex(
            """(?:(?:A/c|Acct|Account|Card)\s*(?:no\.?|ending(?:\s+(?:with|in))?)?\s*[xX*#]*\d{2,6}\b|\b[xX*]{2,}\d{3,4}\b)""",
            RegexOption.IGNORE_CASE,
        )
        val RE_DATE = Regex(
            """\b(?:\d{1,2}[-/]\d{1,2}[-/]\d{2,4}|\d{1,2}[-\s](?:Jan|Feb|Mar|Apr|May|Jun|Jul|Aug|Sep|Oct|Nov|Dec)[a-z]*[-\s]?\d{2,4}|(?:Jan|Feb|Mar|Apr|May|Jun|Jul|Aug|Sep|Oct|Nov|Dec)[a-z]*\s+\d{1,2}(?:,?\s+\d{4})?)\b""",
            RegexOption.IGNORE_CASE,
        )
        val RE_TIME = Regex("""\b\d{1,2}:\d{2}(?::\d{2})?\s*(?:AM|PM)?\b""", RegexOption.IGNORE_CASE)
        val RE_PHONE_BODY = Regex(
            """(?:\+\d{1,3}[\s.-]?(?:\(\d{2,4}\)[\s.-]?)?\d{3,5}[\s.-]?\d{3,5}(?:[\s.-]?\d{2,4})?\b|(?<!\d)(?:91|0)?[6-9]\d{9}\b|\b1800[\s-]?\d{3,7}\b|\(\d{3}\)\s*\d{3}[\s.-]\d{4}\b)""",
        )
        val RE_ID_TOKEN = Regex("""\b(?:[A-Za-z_]+[A-Za-z0-9_]*\d{5,}[A-Za-z0-9_]*|\d{5,}[A-Za-z_][A-Za-z0-9_]*|\d{9,})\b""")
        val RE_CODE = Regex("""\b\d{4,8}\b""")
        val RE_NUM = Regex("""\b\d+(?:\.\d+)?\b""")
        val RE_PERCENT = Regex("""\b\d{1,3}\s*%""")
        val RE_OTP_PHRASE = Regex(
            """\b(otp|one[\s-]?time[\s-]?(?:password|passcode|code)|verification\s+code|login\s+code|passcode|security\s+code|mpin|2fa|two[\s-]?factor|valid\s+for\s+\d+\s*(?:min|sec)|delivery\s+pin|handover\s+(?:otp|pin)|pin\s+to\s+(?:update|verify|reset|confirm|login)|password\s+(?:recovery|reset|to\s+your)|upi\s+registration\s+initiated|unauthorized\s+access|if\s+you\s+have\s+not\s+requested)\b""",
            RegexOption.IGNORE_CASE,
        )
        val RE_DO_NOT_SHARE = Regex(
            """\b(do\s+not\s+share|never\s+share|don'?t\s+share|do\s+not\s+disclose|confidential)\b""",
            RegexOption.IGNORE_CASE,
        )
        val RE_ADVISORY_CUE = Regex(
            """(?:\b(?:rbi\s+kehta|rbi\s+advisory|cyber\s*(?:crime|fraud|safety)|report\s+(?:fraud|spam)\s+(?:at|to)|never\s+asks?\s+for\s+(?:your\s+)?otp|beware\s+of\s+(?:fraud|scam)|sanchar\s*saathi|1930|1909|scammers?\s+are|fake\s+(?:tax|refund|calls|texts)|never\s+share\s+these)\b|सावधान|धोखाधड़ी|साइबर|ಸಂಚಾರ್\s*ಸಾಥಿ|ವಂಚನೆ|ସାଇବର|ଠକେଇ|சைபர்|மோசடி|సైబర్|మోసం|সাইবার|প্রতারণা)""",
            RegexOption.IGNORE_CASE,
        )
        val RE_SCAM_URGENCY = Regex(
            """(?:\b(?:disconnect(?:ed)?|blocked\s+today|account\s+will\s+be\s+(?:blocked|suspended|deactivated)|kyc\s+(?:expired|pending|suspended|blocked|incomplete)|(?:update|complete|verify)\s+(?:your\s+)?kyc|lucky\s+draw|part[\s-]?time\s+job|work\s+from\s+home|customs|blacklisted|unpaid\s+bill|click\s+immediately|without\s+cibil|processing\s+fee|rummy|teen\s*patti|poker|casino|betting|jackpot|welcome\s+bonus|deposit\s+bonus|fantasy\s+(?:bonus|cricket|sports)|free\s+cash|cash\s+tables|win\s+(?:lakhs?|crores?)|bumper\s+pr[0o]fit|sure\s+shot|digital\s+arrest|video\s+verification)\b|\bcmp\s+\d+.*?\btgt\s+\d+\b|ब्लॉक\s+हो\s+जाएगा|घर\s+बैठे\s+कमाएं|बिजली\s+कनेक्शन|काट\s+दिया\s+जाएगा)""",
            RegexOption.IGNORE_CASE,
        )
        val RE_DEBIT_CREDIT = Regex(
            """\b(debited|credited|debit\s+card|credit\s+card|spent\s+on|withdrawn|authorized|avl\.?\s*bal|avail\.?\s*bal|available\s+balance|upi|neft|imps|rtgs|emi|bill\s+due|payment\s+of|txn|transaction|direct\s+deposit|wire\s+transfer|transfer\s+(?:has\s+been|completed|processed)|standing\s+order|limit\s+order|money\s+order|e-?transfer|trade\s+confirm|shares\s+of|brokerage)\b""",
            RegexOption.IGNORE_CASE,
        )
        val RE_ACTIVE_FINANCE = Regex(
            """\b(disbursed|overdue|emi\s+(?:is\s+)?due|due\s+for\s+renewal|policy\s*(?:no\.?|number|related\s+documents)\b|renewal\s+(?:notice|premium)|cashless\s+claim|claim\s*(?:no\.?|request|settled|approved)|mutual\s+fund|expense\s+ratio|\bter\b|folio\s*(?:no\.?)?|annual\s+statement|credited\s+to\s+you|internet\s+banking\s+(?:will|is|discontinu)|old\s+[\w\s]{0,18}bank\s+app|loan\s+(?:application|account|a/c|reference|ekyc))\b""",
            RegexOption.IGNORE_CASE,
        )
        val RE_GOVT_UTILITY = Regex(
            """\b(e-?challan|e\s+challan|parivahan|tdscpc|traces\b|ifms\b|income\s+tax|e-?filing|uidai|aadhaar|epfo|digilocker|dgft\b|iec\s+(?:code|application|details)|mca21|form\s+aoc|srn\b|abha\s+number|national\s+health|sanchar\s*saathi|gov\.in|gov\.uk|irs\.gov|dmv\b|dvla\b|nhs\b|mygov|electricity\s+(?:bill|supply|board|power)|(?:power|service|planned|water|gas)\s+(?:outage|maintenance)|lpg\s+(?:refill|cylinder)|complaint(?:/request)?\s+(?:has\s+been\s+)?(?:registered|resolved)|(?:plan|pack|validity|sms/month|gb/month|min/month)\s+(?:will\s+|is\s+)?expir(?:e|es|ing|ed)|(?:50|80|90|100)%\s+(?:of\s+)?(?:your\s+)?(?:daily\s+)?data|data\s+(?:quota|balance)\s+(?:exhausted|used|consumed))\b""",
            RegexOption.IGNORE_CASE,
        )
        val RE_PROMO_CTA = Regex(
            """\b(flat\s+\d+|%\s*off|cashback|discount|voucher|coupon|pre-?approved|instant\s+loan|apply\s+now|shop\s+now|claim\s+now|limited[\s-]?time|limited[\s-]?period|hurry|exclusive\s+offer|special\s+offer|free\s+delivery|zero\s+fee|reply\s+stop\s+to\s+opt|flash\s+sale|convert\s+.*?\binto\s+.*?\bemi|limit\s+.*?\bincreased|free\s+gift\s+with|upgrade\s+your\s+(?:phone|handset|plan)|download\s+(?:the\s+|our\s+)?(?:[\w]+\s+){0,2}app\b|complimentary|bulk\s+(?:sms|whatsapp)|whatsapp\s+(?:api|marketing|chatbot|business\s+api)|dlt\s+template\s+issue|request\s+to\s+connect|unread\s+(?:chats|messages)|annual\s+voucher|free\s+\d+\s*(?:days|months?)|don'?t\s+miss|recharge\s+with\s+.*?\bget\b|wi-?fi\s+calling\s+for\s+its|recruitment\s+.*?(?:salary|lpa|post))\b""",
            RegexOption.IGNORE_CASE,
        )
        val RE_CURRENCY_CUE = Regex("""\b(?:inr|rs\.?|usd|gbp|eur|aed|sgd|aud|cad)\b""", RegexOption.IGNORE_CASE)
        val RE_DEVANAGARI = Regex("""[\u0900-\u097F]""")
        val RE_INDIC_REGIONAL = Regex("""[\u0980-\u0D7F]""")
        val RE_WORD_TOKEN = Regex("""[a-z0-9_\u0900-\u0D7F]{2,}""")
        val RE_CHAR_WB_SPLIT = Regex("""\S+""")
        val RE_WHITESPACE = Regex("""\s+""")
        val RE_UPI_WORD = Regex("""\bupi\b""", RegexOption.IGNORE_CASE)
    }
}
