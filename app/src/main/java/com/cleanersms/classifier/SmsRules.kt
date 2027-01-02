package com.cleanersms.classifier

import java.net.IDN
import java.util.Locale

/**
 * Deterministic SMS guards ported from the hybrid prototype's rules.py: TRAI/DLT sender
 * parsing, OTP detection (with share-request guard), URL/domain risk and scam cue rules.
 * Pure Kotlin, no Android dependencies.
 */
object SmsRules {

    data class DltInfo(
        val isDlt: Boolean,
        val operator: String?,
        val brandCode: String?,
        val suffix: String?,
    )

    data class UrlInfo(
        val raw: String,
        val host: String,
        val path: String,
        val scheme: String,
        val trusted: Boolean,
        val example: Boolean,
        val shortener: Boolean,
        val ip: Boolean,
        val punycode: Boolean,
        val tld: String,
        val suspiciousTld: Boolean,
        val lookalikeBrand: Boolean,
        val suspiciousHostName: Boolean,
        val brandInPath: Boolean,
        val reasons: List<String>,
        val riskScore: Double,
        val highRisk: Boolean,
    )

    data class OtpInfo(
        val detected: Boolean,
        val via: List<String>,
        val shareRequest: Boolean,
    )

    data class Result(
        val sender: String,
        val senderKind: String,
        val dlt: DltInfo,
        val senderTrusted: Boolean,
        val senderPromo: Boolean,
        val senderGovt: Boolean,
        val senderSpamMarker: Boolean,
        val otpDetected: Boolean,
        val otpVia: List<String>,
        val otpShareRequest: Boolean,
        val urls: List<UrlInfo>,
        val urlCount: Int,
        val urlHighRisk: Boolean,
        val urlRiskMax: Double,
        val urlReasons: List<String>,
        val trustedUrlPresent: Boolean,
        val untrustedUrlPresent: Boolean,
        val cues: Map<String, Boolean>,
        val bankClaim: Boolean,
        val ruleSpam: Boolean,
        val ruleReasons: List<String>,
        val ruleScore: Double,
    )

    // ---------------------------------------------------------------------
    // Trusted brand / government domains (exact host or subdomain match)
    // ---------------------------------------------------------------------
    private val TRUSTED_DOMAINS = setOf(
        "pnbindia.in", "bankofindia.co.in", "bankofbaroda.in", "canarabank.com",
        "unionbankofindia.co.in", "bankofmaharashtra.in", "centralbankofindia.co.in",
        "ucobank.com", "iob.in", "rblbank.com", "rbl.co.in", "au.bank.in", "aubank.in",
        "equitasbank.com", "ujjivansfb.in", "bandhanbank.com", "idfcfirstbank.com",
        "yesbank.in", "indusind.com", "federalbank.co.in", "hsbc.co.in", "citibank.co.in",
        "icicibank.com", "icicidirect.com", "hdfcbank.com", "hdfcsec.com", "axisbank.com",
        "kotak.com", "kotak811.com", "sbi.co.in", "sbiyono.sbi", "onlinesbi.sbi",
        "pnb.bank.in", "bobcard.co.in", "bajajfinserv.in", "bajajfinance.in",
        "tatacapital.com", "zerodha.com", "groww.in", "upstox.com", "angelone.in",
        "nseindia.com", "bseindia.com", "cdslindia.com", "nsdl.co.in", "npci.org.in",
        "licindia.in",
        "smallcase.com", "dezerv.in", "finvu.in", "tickertape.in", "transunioncibil.com",
        "cibil.com", "cred.club",
        "paytm.com", "phonepe.com", "googlepay.com", "amazonpay.in", "bhim.org",
        "amazon.in", "amazon.com", "amzn.in", "flipkart.com", "myntra.com", "ajio.com",
        "meesho.com", "nykaa.com", "tatacliq.com", "bigbasket.com", "jiomart.com",
        "blinkit.com", "zepto.co.in", "swiggy.com", "zomato.com", "dominos.in",
        "makemytrip.com", "goibibo.com", "irctc.co.in", "irctc.gov.in", "indigo.in",
        "goindigo.in", "airtel.in", "jio.com", "vi.in", "bsnl.in", "bsnl.co.in",
        "tata.com", "tanishq.co.in", "apollo247.com", "playo.co",
        "delhivery.com", "shadowfax.in", "xpressbees.com", "bluedart.com", "dtdc.in",
        "uidai.gov.in", "incometax.gov.in", "epfindia.gov.in", "indianrail.gov.in",
        "indianrailways.gov.in", "mea.gov.in", "ndma.gov.in", "indiapost.gov.in",
        "mahadiscom.in", "maharashtra.gov.in",
        "google.com", "whatsapp.com", "microsoft.com", "netflix.com", "spotify.com",
    )

    private val BRAND_TOKENS = setOf(
        "hdfc", "hdfcbank", "icici", "icicibank", "sbi", "statebank", "axis", "axisbank",
        "kotak", "kotakbank", "yesbank", "indusind", "federalbank", "bankofbaroda", "pnb",
        "canarabank", "unionbank", "idfc", "idfcfirst", "aubank", "bajaj", "bajajfinserv",
        "hsbc", "bobcard", "lic", "licindia", "smallcase", "dezerv", "finvu", "tickertape",
        "cibil", "cred", "paytm", "phonepe", "googlepay", "bhim", "amazon", "amzn",
        "flipkart", "myntra", "ajio", "meesho", "nykaa", "tatacliq", "bigbasket",
        "jiomart", "blinkit", "zepto", "swiggy", "zomato", "dominos", "makemytrip",
        "goibibo", "irctc", "indigo", "goindigo", "airtel", "jio", "vi", "bsnl",
        "delhivery", "shadowfax", "xpressbees", "bluedart", "dtdc", "indiapost",
        "uidai", "incometax", "epfo", "epfindia", "indianrail", "indianrailways",
        "mea", "ndma", "mahadiscom", "mseb", "apollo247", "netflix", "spotify",
    )

    private val SHORTENERS = setOf(
        "bit.ly", "tinyurl.com", "tinyurl.cc", "tiny.cc", "t.co", "goo.gl", "rb.gy",
        "is.gd", "cutt.ly", "shorturl.at", "lnkd.in", "ow.ly", "buff.ly", "rebrand.ly",
        "s.id", "shrtco.de", "bl.ink", "t.ly", "clck.ru", "v.gd", "adf.ly", "bit.do",
    )

    private val SUSPICIOUS_TLDS = setOf(
        "xyz", "top", "club", "online", "site", "shop", "live", "icu", "buzz", "click",
        "link", "rest", "monster", "quest", "cfd", "sbs", "lol", "vip", "win", "bid",
        "loan", "work", "date", "review", "country", "stream", "download", "racing",
        "gdn", "ml", "tk", "ga", "cf", "gq", "ru", "cn",
    )

    // Host tokens that clearly signal a scam portal on their own. Generic words that occur in
    // real bank/payment hosts (bank, pay, bill, secure, login, account, update, support) are
    // deliberately absent; a suspicious host name is only a weak signal (0.55) anyway.
    private val SUSPICIOUS_HOST_RE = ci(
        """(?:^|[.\-])(verify|signin|kyc|wallet|refund|helpdesk|reward|loan|claim|prize|win)(?![a-z])""",
    )

    // DLT header: two-letter operator/principal + brand code + category suffix
    private val DLT_RE = Regex("""([A-Z]{2})-([A-Z0-9]{2,12})-([STGPC])""", RegexOption.IGNORE_CASE)

    // Bank/financial sender IDs that are sent as bare alphanumeric headers (no TRAI -T/-S/-G
    // suffix) on some networks; treat those as trusted bank senders too.
    private val BARE_TRUSTED_SENDER_CODES = setOf(
        "HDFCBK", "ICICIB", "SBIBNK", "AXISBK", "KOTAKB", "FEDBNK", "IDFCFB", "INDUSB",
        "PNBSMS", "UNIONB", "YESBNK", "AUBANK", "BOB", "BOBTXN", "BOBCRD", "BOIIND",
        "CANBNK", "HSBCIN", "BAJAJF", "CREDIN", "PAYTM", "PAYTMB", "PHONPE",
    )

    private val TRUSTED_SENDER_CODES = setOf(
        "HDFCBK", "ICICIB", "SBIBNK", "AXISBK", "KOTAKB", "PAYTM", "PAYTMB", "AIRTEL",
        "JIO", "JIOINF", "BSNL", "VI", "VICARE", "AMAZN", "FLPKRT", "MYNTRA", "SWGGY",
        "ZOMATO", "ZMATO", "BLINKT", "blnkit", "BIGBKT", "NYKAAA",
        "TATCLQ", "MMTRIP", "INDIGO", "BLUJAY", "IRCTCI", "IRSMSa", "UIDAI",
        "INCTAX", "EPFOIN", "EPFOHO", "MEAGOV", "MYGOV", "IPOSIN", "INPOST", "LICIND",
        "BAJAJF", "FEDBNK", "IDFCFB", "INDUSB", "PNBSMS", "UNIONB", "YESBNK", "AUBANK",
        "BOB", "BOBTXN", "BOBCRD", "BOIIND", "CANBNK", "HSBCIN", "PHONPE",
        "DELHIV", "SHDFAX", "XPBEES", "BLUDRT", "APWELL", "RAINBO", "SMLCSE", "MFCENT",
        "CREDIN", "PLAYOO", "TKRTPE", "BSLERI", "PLUXEE", "BLNKIT",
    )

    // ---------------------------------------------------------------------
    // URL extraction
    // ---------------------------------------------------------------------
    private val SCHEME_URL = ci("""\bhttps?://[^\s<>"'\)\]\}]+""")
    private val WWW_URL = ci("""\bwww\.[^\s<>"'\)\]\}]+""")
    private const val TLD_ALT =
        """(?:co\.in|gov\.in|nic\.in|org\.in|net\.in|ac\.in|edu\.in|com|co|in|net|org|io|ai|app|dev|me|info|biz|xyz|top|club|online|site|shop|live|icu|buzz|click|link|rest|monster|quest|cfd|sbs|lol|vip|win|bid|loan|work|date|review|country|stream|download|racing|gdn|ml|tk|ga|cf|gq|ru|cn|ly|gl|cc|example)"""
    private val BARE_URL = ci(
        """(?<![@\w.\-])(?:[a-z0-9](?:[a-z0-9\-]{0,61}[a-z0-9])?\.)+$TLD_ALT(?:/[^\s<>"'\)\]\}]*+)?""",
    )
    private const val TRAIL = ".,;:!?)]}'\""

    private val SCHEME_PREFIX = Regex("""^[a-z][a-z0-9+.\-]*://""", RegexOption.IGNORE_CASE)
    private val IP_RE = Regex("""(?:\d{1,3}\.){3}\d{1,3}""")
    private val PATH_SPLIT = Regex("""[^a-z0-9]+""")

    fun extractUrls(text: String): List<String> {
        val raw = ArrayList<String>()
        val spans = ArrayList<IntRange>()
        for (regex in listOf(SCHEME_URL, WWW_URL)) {
            for (match in regex.findAll(text)) {
                raw.add(match.value)
                spans.add(match.range)
            }
        }
        for (match in BARE_URL.findAll(text)) {
            if (spans.any { it.first <= match.range.first && match.range.last <= it.last }) continue
            raw.add(match.value)
            spans.add(match.range)
        }
        val out = ArrayList<String>()
        val seen = HashSet<String>()
        for (candidate in raw) {
            val s = candidate.trimEnd { it in TRAIL }
            if (s.isEmpty() || !seen.add(s.lowercase(Locale.ROOT))) continue
            out.add(s)
        }
        return out
    }

    private fun parseHost(raw: String): Triple<String, String, String> {
        var s = raw.trim()
        if (!SCHEME_PREFIX.containsMatchIn(s)) s = "http://$s"
        val schemeEnd = s.indexOf("://")
        if (schemeEnd < 0) return Triple("", "", "")
        val scheme = s.substring(0, schemeEnd).lowercase(Locale.ROOT)
        var rest = s.substring(schemeEnd + 3)
        val hash = rest.indexOf('#')
        if (hash >= 0) rest = rest.substring(0, hash)
        val query = rest.indexOf('?')
        if (query >= 0) rest = rest.substring(0, query)
        val slash = rest.indexOf('/')
        var authority = if (slash >= 0) rest.substring(0, slash) else rest
        val path = if (slash >= 0) rest.substring(slash) else ""
        val at = authority.lastIndexOf('@')
        if (at >= 0) authority = authority.substring(at + 1)
        var host = authority
        val colon = host.lastIndexOf(':')
        if (colon >= 0 && host.indexOf(']') < colon) host = host.substring(0, colon)
        host = host.lowercase(Locale.ROOT).trimEnd('.')
        return Triple(host, path, scheme)
    }

    private fun isIp(host: String): Boolean = IP_RE.matchEntire(host) != null

    // RBI's .bank.in, SBI's .sbi and the government .gov.in/.nic.in TLDs are official-only
    // namespaces; any host under them is trusted without listing every bank/branch.
    private val TRUSTED_SUFFIXES = listOf("bank.in", "sbi", "gov.in", "nic.in")

    private fun domainTrusted(host: String): Boolean =
        TRUSTED_DOMAINS.any { host == it || host.endsWith(".$it") } ||
            TRUSTED_SUFFIXES.any { host == it || host.endsWith(".$it") }

    private fun isExample(host: String): Boolean = host == "example" || host.endsWith(".example")

    private fun looksLikeBrand(host: String): Boolean {
        if (host.isEmpty()) return false
        val labels = host.split('.')
        val parts = HashSet<String>()
        for (label in labels) parts.addAll(label.split('-'))
        for (label in labels) {
            if (label.startsWith("xn--")) {
                runCatching { IDN.toUnicode(label).lowercase(Locale.ROOT) }
                    .getOrNull()?.let { parts.addAll(it.split('-')) }
            }
        }
        return parts.any { it in BRAND_TOKENS }
    }

    fun analyzeUrl(raw: String): UrlInfo {
        val (host, path, scheme) = parseHost(raw)
        val reasons = ArrayList<String>()
        val trusted = domainTrusted(host)
        val example = isExample(host)
        val isShort = host in SHORTENERS
        val ip = isIp(host)
        val puny = host.split('.').any { it.startsWith("xn--") }
        val tld = if (host.contains('.')) host.substringAfterLast('.') else ""
        val badTld = tld in SUSPICIOUS_TLDS
        var lookalike = false
        var brandInPath = false
        var suspiciousHost = false
        if (!trusted && !example && host.isNotEmpty()) {
            lookalike = looksLikeBrand(host)
            suspiciousHost = SUSPICIOUS_HOST_RE.containsMatchIn(host)
            val pathParts = path.lowercase(Locale.ROOT).split(PATH_SPLIT).toSet()
            brandInPath = pathParts.any { it in BRAND_TOKENS } &&
                listOf("login", "verify", "kyc", "secure", "update").any { path.lowercase(Locale.ROOT).contains(it) }
        }
        if (!trusted && !example) {
            if (isShort) reasons.add("shortener")
            if (ip) reasons.add("ip_url")
            if (puny) reasons.add("punycode")
            if (badTld) reasons.add("suspicious_tld")
            if (lookalike) reasons.add("lookalike_brand")
            if (suspiciousHost) reasons.add("suspicious_host_name")
            if (brandInPath) reasons.add("brand_in_path")
            if (scheme == "http") reasons.add("http_not_https")
        }
        val weights = mapOf(
            "lookalike_brand" to 0.9, "punycode" to 0.95, "ip_url" to 0.85,
            "suspicious_tld" to 0.75, "shortener" to 0.65, "brand_in_path" to 0.7,
            "suspicious_host_name" to 0.55, "http_not_https" to 0.1,
        )
        var score = 0.0
        for (reason in reasons) score += weights[reason] ?: 0.0
        val riskScore = minOf(1.0, score)
        // A strong reason alone makes a URL high risk; a weak host-name hit (0.55) needs another
        // signal to reach the 0.65 bar, and plain http (0.1) never does on its own.
        val high = reasons.any {
            it in setOf(
                "lookalike_brand", "punycode", "ip_url", "suspicious_tld", "shortener",
                "brand_in_path",
            )
        } || riskScore >= 0.65 - 1e-9
        return UrlInfo(
            raw = raw,
            host = host,
            path = path,
            scheme = scheme,
            trusted = trusted,
            example = example,
            shortener = isShort,
            ip = ip,
            punycode = puny,
            tld = tld,
            suspiciousTld = badTld,
            lookalikeBrand = lookalike,
            suspiciousHostName = suspiciousHost,
            brandInPath = brandInPath,
            reasons = reasons,
            riskScore = riskScore,
            highRisk = high,
        )
    }

    // ---------------------------------------------------------------------
    // OTP detection + share-request detection
    // ---------------------------------------------------------------------
    private val DIGIT_CODE = Regex("""(?<![\d.,])(\d{3,8})(?![\d.,])""")
    private val OTP_WORD = ci("""\b(otp|o\.t\.p|one[\s-]?time\s+password)\b""")
    private val OTP_CODE_WORD = ci(
        """\b(verification|authorization|authentication|security|login|log[\s-]?in|sign[\s-]?in|access|delivery|confirmation|registration|verify)\s+(code|pin|passcode)\b""",
    )
    private val CODE_IS = ci(
        """\b(?:your|the)\s+[a-z0-9\s]{0,25}\bcode\s*(?::|is)\s*\d{3,4}(?:[-\s]\d{3,4})?\b""",
    )
    private val USE_AS = ci("""\buse\s+\d{4,8}\s+as\s+(?:the|your)\b""")
    private val NUM_THEN_OTP = ci(
        """\b\d{4,8}\s*(?:is|:)?\s*(?:the|your)?\s*(?:otp|one[\s-]?time\s+password|verification code|authorization code|authentication code|security code|login code|delivery code|sign[\s-]?in code)\b""",
    )
    private val NEG_SHARE = ci(
        """(never|do not|don't|dont|not|no)\s+(?:to\s+)?(share|tell|provide|send|confirm|disclose)|share\s+(?:it\s+|this\s+|the\s+\w+\s+)?(?:with\s+)?(?:no\s*one|anyone)|share\s+na\s+karein|share\s+nahi|kisi\s+ke\s+saath\s+share\s+na""",
    )
    private val RISKY_SHARE_TARGET = ci(
        """\b(executive|bank\s*(staff|official|officer|executive|manager)|officer|(?:bank|our|customer\s*care|company|collection)\s+agent|customer\s*care|verification\s+team|our\s+team|representative|manager|on\s+call|whatsapp|call\s+you)\b""",
    )
    private val POSITIVE_SHARE = ci(
        """\b(share|send|tell|provide|confirm|batayein|bataiye|bhejein|bhejiye)\b|share\s+(?:karein|karo|kar\s+do|kar\s+dein)|bata\s*(?:dijiye|diye|do|dein|denge|o|iye|yein)|bhej\s*(?:dijiye|diye|do|dein)""",
    )

    fun detectOtp(text: String): OtpInfo {
        if (text.isEmpty()) return OtpInfo(false, emptyList(), false)
        val via = ArrayList<String>()
        val hasDigit = DIGIT_CODE.containsMatchIn(text)
        if (OTP_WORD.containsMatchIn(text) && hasDigit) via.add("otp_keyword")
        if (OTP_CODE_WORD.containsMatchIn(text) && hasDigit) via.add("code_keyword")
        if (NUM_THEN_OTP.containsMatchIn(text)) via.add("number_then_otp")
        if (USE_AS.containsMatchIn(text)) via.add("use_as")
        if (CODE_IS.containsMatchIn(text)) via.add("your_code_is")
        val detected = via.isNotEmpty()
        var shareRequest = false
        if (detected) {
            val stripped = NEG_SHARE.replace(text, " ")
            if (POSITIVE_SHARE.containsMatchIn(stripped) && RISKY_SHARE_TARGET.containsMatchIn(stripped)) {
                shareRequest = true
            }
        }
        return OtpInfo(detected, via, shareRequest)
    }

    // ---------------------------------------------------------------------
    // Scam / legitimacy cue lexicons
    // ---------------------------------------------------------------------
    private val CUES: Map<String, Regex> = linkedMapOf(
        "kyc" to ci("""\bkyc\b|know\s+your\s+customer"""),
        "account_block" to ci(
            """\b(account|a/c|acct|card)\b[^.]{0,45}\b(blocked|frozen|suspended|deactivated|closed|block\s+ho|freeze)\b|\b(blocked|frozen|suspended|deactivated)\b[^.]{0,25}\b(account|a/c|acct|card)\b|\bunblock\b|\breactivate\b|\baccount\s+block\s+ho\s+jayega\b""",
        ),
        "urgency" to ci(
            """\b(urgent|urgently|immediately|within\s+24\s*(hours|hrs)|tonight|last\s+chance|final\s+notice|expires?\s+today|expire\s+ho\s+jaayega|aaj\s+raat|turant|warna|within\s+2\s+hours|within\s+24\s+hrs)\b|\bwithin\s+(?:a\s+day|24\s*h)\b""",
        ),
        "verify" to ci("""\b(verify|verification|validate|reactivate|activation)\b"""),
        "click" to ci(
            """\b(click\s+(here|now|the\s+link|to|this)|tap\s+(here|this\s+link)|click\s+https?://|link\s+par\s+click|is\s+link\s+par\s+click)\b""",
        ),
        "prize" to ci(
            """\b(won|winner|win|winning|lottery|lucky\s+draw|prize|jackpot|free\s+entry|free\s+iphone|free\s+gift|free\s+smartphone|selected\s+for\s+a\s+free|inaam|jeeta|jeeti|reward)\b""",
        ),
        "prize_action" to ci(
            """(processing\s+fee|registration\s+fee|claim|reply\s+yes|send\s+(?:your\s+)?bank\s+details|upi\s+id|text\s+\w+\s+to\s+\d{4,6}|text\s+win|pay\s+rs\.?\s*\d+|send\s+rs\.?\s*\d+|fee\s+bhejein)""",
        ),
        "upi_pin" to ci(
            """\b(upi\s+pin)\b|\b(enter|put|input)\b[^.]{0,40}\bpin\b[^.]{0,40}\b(receive|refund|claim|money)\b|\bcollect\s+request\b[^.]{0,80}\b(approve|pin)\b|\bpin\b[^.]{0,40}\b(to\s+receive|receive\s+money)\b""",
        ),
        "digital_arrest" to ci(
            """\b(cbi|police|cyber\s+cell|crime\s+branch|money\s+laundering|arrest|skype|fir\b|verification\s+fee|parcel\s+with\s+drugs)\b""",
        ),
        "loan" to ci(
            """\b(instant\s+loan|personal\s+loan\s+up\s+to|loan\s+of\s+rs|loan\s+approved|loan\s+up\s+to|loan\s+without\s+documents|loan\s+with\s+no\s+documents|bina\s+documents\s+ke|loan\s+bina\s+documents\s+ke)\b|personal\s+loan[^.]{0,40}(no\s+documents|without\s+documents)""",
        ),
        "delivery_issue" to ci(
            """\b(parcel|package|shipment|order)\b[^.]{0,70}\b(held|customs|failed|could\s+not\s+be\s+delivered|reschedule|undelivered|redelivery)\b|\bdelivery\s+failed\b|\breschedule\s+and\s+pay\b""",
        ),
        "refund_issue" to ci(
            """\brefund\b[^.]{0,60}\b(fail|failed|hold|on\s+hold|pending|claim)\b|\b(fail|failed|hold|on\s+hold|pending)\b[^.]{0,40}\brefund\b""",
        ),
        "utility_threat" to ci(
            """\b(electricity|power|bijli|gas|bill|connection)\b[^.]{0,80}\b(disconnect|disconnection|connection\s+cut|cut\s+ho|unpaid|payment\s+failed|will\s+be\s+disconnected|face\s+disconnection)\b|\b(power\s+bill\s+payment\s+failed|electricity\s+connection\s+will\s+be)\b""",
        ),
        "work_home" to ci(
            """\b(work\s+from\s+home|earn\s+rs\.?\s*[\d,]+\s+(daily|weekly|monthly)|get\s+rich\s+quick|no\s+experience\s+needed|part[\s-]?time\s+job\s+from\s+home)\b""",
        ),
        "promo_scarcity" to ci(
            """\b(limited\s+stock|limited\s+time|hurry|only\s+for\s+you|exclusive\s+offer|flat\s+\d+%?\s*off|up\s+to\s+\d+%?\s*off|free\s+iphone|free\s+gift|selected\s+for\s+a\s+free)\b""",
        ),
        "spam_marker" to ci("""\bSPAM\b\s*[|:]"""),
        "bank_or_kyc_update" to ci(
            """\b(update|complete|pending|incomplete|expire|expiring|blocked|frozen|locked|suspended|verify)\b""",
        ),
    )

    private val URL_CONTEXT_CUES = setOf(
        "kyc", "account_block", "verify", "click", "prize", "prize_action", "upi_pin",
        "digital_arrest", "loan", "delivery_issue", "refund_issue", "utility_threat",
        "work_home", "promo_scarcity", "urgency",
    )

    private val BANK_CLAIM_TOKENS = listOf(
        "hdfc", "icici", "sbi", "axis", "kotak", "paytm", "phonepe", "amazon",
        "flipkart", "myntra", "irctc", "india post", "indiapost", "lic", "epfo",
        "uidai", "airtel", "jio", "vi ", "bsnl", "netflix", "whatsapp",
    )

    private val SPAM_WORD = ci("""\bSPAM\b""")
    private val PAY_RS = ci("""\bpay\b[^.]{0,20}\brs""")
    private val SHORTCODE_RE = Regex("""\d{4,6}""")
    private val PHONE_RE = Regex("""\+?\d{10,13}""")

    fun analyze(text: String, sender: String = ""): Result {
        val body = text
        val cleanSender = sender.trim()
        val dltMatch = DLT_RE.matchEntire(cleanSender)
        val dlt = DltInfo(
            isDlt = dltMatch != null,
            operator = dltMatch?.groupValues?.get(1)?.uppercase(Locale.ROOT),
            brandCode = dltMatch?.groupValues?.get(2)?.uppercase(Locale.ROOT),
            suffix = dltMatch?.groupValues?.get(3)?.uppercase(Locale.ROOT),
        )
        val isShortcode = SHORTCODE_RE.matchEntire(cleanSender) != null
        val isPhone = PHONE_RE.matchEntire(cleanSender) != null
        val senderKind = when {
            dlt.isDlt -> "dlt"
            isShortcode -> "shortcode"
            isPhone -> "phone"
            else -> "unknown"
        }
        val senderTrusted = (dlt.isDlt && dlt.suffix in setOf("T", "S", "G") && dlt.brandCode in TRUSTED_SENDER_CODES) ||
            (!dlt.isDlt && cleanSender.uppercase(Locale.ROOT) in BARE_TRUSTED_SENDER_CODES)
        val senderPromo = dlt.isDlt && dlt.suffix == "P"
        val senderGovt = dlt.isDlt && dlt.suffix == "G"

        val otp = detectOtp(body)
        val urls = extractUrls(body).map { analyzeUrl(it) }
        val risky = urls.filter { it.highRisk }
        val maxRisk = urls.maxOfOrNull { it.riskScore } ?: 0.0
        val urlReasons = urls.flatMap { it.reasons }.toSortedSet().toList()
        val trustedUrlPresent = urls.any { it.trusted || it.example }
        val untrustedUrls = urls.filter { !it.trusted && !it.example }

        val cues = LinkedHashMap<String, Boolean>()
        for ((name, regex) in CUES) cues[name] = regex.containsMatchIn(body)
        cues["otp_share_request"] = otp.shareRequest

        val lower = body.lowercase(Locale.ROOT)
        val bankClaim = BANK_CLAIM_TOKENS.any { lower.contains(it) }
        val senderSpamMarker = cues["spam_marker"] == true || (
            SPAM_WORD.containsMatchIn(body.take(40)) &&
                (cues["loan"] == true || cues["work_home"] == true || lower.contains("earn") || lower.contains("loan"))
            )
        val highRiskUrl = risky.isNotEmpty()
        val riskWithContext = risky.isNotEmpty() && URL_CONTEXT_CUES.any { cues[it] == true }

        val reasons = ArrayList<String>()
        if (senderSpamMarker) reasons.add("sender_spam_marker")
        if (otp.shareRequest) reasons.add("otp_share_request")
        if (cues["upi_pin"] == true) reasons.add("upi_pin_request")
        if (cues["digital_arrest"] == true) reasons.add("digital_arrest")
        if (cues["work_home"] == true && (cues["prize"] == true || cues["loan"] == true || lower.contains("earn"))) {
            reasons.add("work_from_home_scam")
        }
        if (cues["prize"] == true && cues["prize_action"] == true) reasons.add("prize_scam")
        if (cues["loan"] == true && (
                cues["prize_action"] == true || highRiskUrl || lower.contains("whatsapp") ||
                    lower.contains("bina documents") || lower.contains("without documents") ||
                    lower.contains("no documents")
                )
        ) reasons.add("loan_scam")
        if (cues["delivery_issue"] == true && (
                highRiskUrl || cues["prize_action"] == true || PAY_RS.containsMatchIn(body)
                )
        ) reasons.add("delivery_scam")
        if (cues["refund_issue"] == true && (
                highRiskUrl || cues["bank_or_kyc_update"] == true || lower.contains("bank details")
                )
        ) reasons.add("refund_scam")
        // A KYC/utility threat only becomes a link scam with a genuinely risky untrusted URL
        // (not just any link, and never a trusted bank/government domain).
        val riskyUntrusted = untrustedUrls.any { it.highRisk || it.riskScore >= 0.5 }
        if (cues["kyc"] == true && cues["bank_or_kyc_update"] == true && riskyUntrusted) {
            reasons.add("kyc_link_scam")
        }
        if (cues["utility_threat"] == true && riskyUntrusted) {
            reasons.add("utility_link_scam")
        }
        if (highRiskUrl && (riskWithContext || cues["click"] == true || bankClaim || otp.detected)) {
            reasons.add("risky_url_with_context")
        }
        if (highRiskUrl && risky.any { it.lookalikeBrand || it.punycode || it.ip || it.suspiciousHostName }) {
            reasons.add("high_risk_url")
        }
        val deduped = ArrayList<String>()
        for (reason in reasons) if (reason !in deduped) deduped.add(reason)

        val ruleSpam = deduped.isNotEmpty()
        return Result(
            sender = cleanSender,
            senderKind = senderKind,
            dlt = dlt,
            senderTrusted = senderTrusted,
            senderPromo = senderPromo,
            senderGovt = senderGovt,
            senderSpamMarker = senderSpamMarker,
            otpDetected = otp.detected,
            otpVia = otp.via,
            otpShareRequest = otp.shareRequest,
            urls = urls,
            urlCount = urls.size,
            urlHighRisk = highRiskUrl,
            urlRiskMax = maxRisk,
            urlReasons = urlReasons,
            trustedUrlPresent = trustedUrlPresent,
            untrustedUrlPresent = untrustedUrls.isNotEmpty(),
            cues = cues,
            bankClaim = bankClaim,
            ruleSpam = ruleSpam,
            ruleReasons = deduped,
            ruleScore = if (ruleSpam) 1.0 else 0.0,
        )
    }

    private fun ci(pattern: String) = Regex("(?iu)$pattern")
}
