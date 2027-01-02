package com.cleanersms.classifier

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SmsRulesTest {
    @Test
    fun parsesDltHeadersAndSenderKinds() {
        val trusted = SmsRules.analyze("Rs.500 debited from your account", "VM-HDFCBK-T")
        assertTrue(trusted.dlt.isDlt)
        assertEquals("VM", trusted.dlt.operator)
        assertEquals("HDFCBK", trusted.dlt.brandCode)
        assertEquals("T", trusted.dlt.suffix)
        assertEquals("dlt", trusted.senderKind)
        assertTrue(trusted.senderTrusted)
        assertFalse(trusted.senderPromo)
        assertFalse(trusted.senderGovt)

        val promo = SmsRules.analyze("Great offer inside", "AD-OFFER-P")
        assertTrue(promo.dlt.isDlt)
        assertTrue(promo.senderPromo)
        assertFalse(promo.senderTrusted)

        val govt = SmsRules.analyze("Notice", "AD-GOVIN-G")
        assertTrue(govt.senderGovt)
        assertFalse(govt.senderTrusted)

        val noSuffix = SmsRules.analyze("Hello", "VM-HDFCBK")
        assertFalse(noSuffix.dlt.isDlt)
        assertEquals("unknown", noSuffix.senderKind)

        // Bare known bank sender IDs (non-DLT form) still get bank-sender protection.
        val bareBank = SmsRules.analyze("Rs.500 debited from your account", "HDFCBK")
        assertTrue(bareBank.senderTrusted)
        assertTrue(SmsRules.analyze("Rs.500 debited", "AXISBK").senderTrusted)
        assertTrue(SmsRules.analyze("Rs.500 debited", "ICICIB").senderTrusted)
        assertTrue(SmsRules.analyze("Rs.500 debited", "SBIBNK").senderTrusted)
        assertTrue(SmsRules.analyze("Rs.500 debited", "KOTAKB").senderTrusted)
        assertFalse(SmsRules.analyze("Hello", "MEESHO").senderTrusted)

        assertEquals("shortcode", SmsRules.analyze("Hi", "620014").senderKind)
        assertEquals("phone", SmsRules.analyze("Hi", "+919876543210").senderKind)
        assertEquals("unknown", SmsRules.analyze("Hi", "MEESHO").senderKind)
    }

    @Test
    fun analyzesRiskyAndTrustedUrls() {
        val lookalike = SmsRules.analyzeUrl("http://axisbank-verify.in/login")
        assertFalse(lookalike.trusted)
        assertTrue(lookalike.lookalikeBrand)
        assertTrue(lookalike.highRisk)
        assertTrue(lookalike.reasons.contains("lookalike_brand"))
        assertTrue(lookalike.reasons.contains("http_not_https"))
        assertEquals("axisbank-verify.in", lookalike.host)
        assertEquals("/login", lookalike.path)
        assertEquals("http", lookalike.scheme)

        val trusted = SmsRules.analyzeUrl("https://www.hdfcbank.com/personal")
        assertTrue(trusted.trusted)
        assertTrue(trusted.reasons.isEmpty())
        assertFalse(trusted.highRisk)
        assertEquals(0.0, trusted.riskScore, 0.0)

        val short = SmsRules.analyzeUrl("tinyurl.cc/scam")
        assertTrue(short.shortener)
        assertTrue(short.highRisk)
        assertTrue(short.reasons.contains("shortener"))

        val ip = SmsRules.analyzeUrl("http://192.168.1.20/login")
        assertTrue(ip.ip)
        assertTrue(ip.highRisk)
        assertTrue(ip.reasons.contains("ip_url"))

        val puny = SmsRules.analyzeUrl("http://xn--hdfc-kyc.in/verify")
        assertTrue(puny.punycode)
        assertTrue(puny.highRisk)
        assertTrue(puny.reasons.contains("punycode"))

        val badTld = SmsRules.analyzeUrl("http://paytm-kyc-update.xyz/login")
        assertTrue(badTld.suspiciousTld)
        assertTrue(badTld.highRisk)
        assertTrue(badTld.reasons.contains("suspicious_tld"))

        val brandPath = SmsRules.analyzeUrl("http://evil.com/hdfcbank/login")
        assertTrue(brandPath.brandInPath)
        assertTrue(brandPath.highRisk)
        assertTrue(brandPath.reasons.contains("brand_in_path"))

        val plainHttp = SmsRules.analyzeUrl("http://random-site.io/help")
        assertEquals(listOf("http_not_https"), plainHttp.reasons)
        assertFalse(plainHttp.highRisk)
        assertEquals(0.1, plainHttp.riskScore, 1e-9)

        val example = SmsRules.analyzeUrl("https://acme.example/f")
        assertTrue(example.example)
        assertTrue(example.reasons.isEmpty())

        // Official bank/government namespaces are trusted without listing every domain.
        for (url in listOf(
            "https://hdfc.bank.in/personal/kyc",
            "https://www.sbiyono.sbi/",
            "https://netbanking.hdfcbank.com/netbanking/",
            "https://www.maharashtra.gov.in/",
            "https://results.nic.in/",
            "https://www.rblbank.com/",
            "https://www.pnbindia.in/",
            "https://www.zerodha.com/",
            "https://www.nseindia.com/",
            "https://www.npci.org.in/",
        )) {
            val info = SmsRules.analyzeUrl(url)
            assertTrue("$url should be trusted", info.trusted)
            assertTrue("$url should have no reasons", info.reasons.isEmpty())
            assertFalse("$url should not be high risk", info.highRisk)
        }

        // Generic bank/pay words in a host are no longer suspicious on their own.
        val genericHost = SmsRules.analyzeUrl("https://bank-info-login.com")
        assertFalse(genericHost.suspiciousHostName)
        assertFalse(genericHost.highRisk)
        assertEquals(0.0, genericHost.riskScore, 0.0)

        // suspicious_host_name (0.55) alone is a weak signal, not high risk; plain http alone neither.
        val weakHost = SmsRules.analyzeUrl("https://refund-status.com")
        assertTrue(weakHost.suspiciousHostName)
        assertFalse(weakHost.highRisk)
        assertEquals(0.55, weakHost.riskScore, 1e-9)
        val httpsOnly = SmsRules.analyzeUrl("http://random-site.io/help")
        assertFalse(httpsOnly.highRisk)
    }

    @Test
    fun kycAndUtilityRulesNeedARiskyUntrustedLink() {
        val benignLink = SmsRules.analyze("Complete your KYC update at https://www.hdfcbank.com/kyc", "VM-HDFCBK-T")
        assertFalse(benignLink.ruleSpam)
        assertTrue(benignLink.ruleReasons.isEmpty())

        val harmlessUntrusted = SmsRules.analyze(
            "Complete KYC update at https://random-site.io/help",
            "AD-UNKN-S",
        )
        assertFalse("an untrusted but zero-risk link is not a KYC scam", harmlessUntrusted.ruleSpam)
        assertFalse(harmlessUntrusted.ruleReasons.contains("kyc_link_scam"))

        val utilityBenign = SmsRules.analyze(
            "Electricity bill payment failed, update at https://random-site.io/help",
            "AD-UNKN-S",
        )
        assertFalse("an untrusted but zero-risk link is not a utility scam", utilityBenign.ruleSpam)
        assertFalse(utilityBenign.ruleReasons.contains("utility_link_scam"))

        val riskyKyc = SmsRules.analyze(
            "Complete KYC update or account will be blocked: http://sbi-kyc-update.in",
            "AD-SBI-S",
        )
        assertTrue(riskyKyc.ruleSpam)
        assertTrue(riskyKyc.ruleReasons.contains("kyc_link_scam"))

        val riskyUtility = SmsRules.analyze(
            "URGENT: Your electricity connection will be disconnected tonight due to unpaid bill. " +
                "Pay immediately: http://quick-bill-pay.xyz",
            "AD-ELECT-P",
        )
        assertTrue(riskyUtility.ruleSpam)
        assertTrue(riskyUtility.ruleReasons.contains("utility_link_scam"))
    }

    @Test
    fun extractsUrlsWithoutDoubleCounting() {
        assertEquals(
            listOf("https://acme.example/pay", "tinyurl.cc/scam"),
            SmsRules.extractUrls("Pay at https://acme.example/pay or tinyurl.cc/scam."),
        )
        assertEquals(listOf("www.example.com/a"), SmsRules.extractUrls("Visit www.example.com/a."))
        assertEquals(emptyList<String>(), SmsRules.extractUrls("Call 9876543210"))
    }

    @Test
    fun detectsOtpsAndOnlyFlagsRiskyShareRequests() {
        val standard = SmsRules.detectOtp("Your OTP is 482913 Do not share it with anyone.")
        assertTrue(standard.detected)
        assertTrue(standard.via.contains("otp_keyword"))
        assertFalse(standard.shareRequest)

        // rules.py's digit regex deliberately skips numbers followed by '.', ',', etc.
        assertFalse(SmsRules.detectOtp("Your OTP is 482913. Do not share it with anyone.").detected)

        val warning = SmsRules.detectOtp("Never share OTP 4821 with bank staff.")
        assertTrue(warning.detected)
        assertFalse("negated warning is not a share request", warning.shareRequest)

        val share = SmsRules.detectOtp("Your OTP is 4821 Share it with the bank executive now.")
        assertTrue(share.detected)
        assertTrue(share.shareRequest)

        val hinglish = SmsRules.detectOtp("OTP 4821 hai, bank executive ko bata dijiye")
        assertTrue(hinglish.detected)
        assertTrue(hinglish.shareRequest)

        val ride = SmsRules.detectOtp("Share OTP 4821 with the delivery partner to accept your order.")
        assertTrue(ride.detected)
        assertFalse("ride/delivery partner is not a risky target", ride.shareRequest)

        val codeIs = SmsRules.detectOtp("Your verification code: 7312")
        assertTrue(codeIs.detected)
        assertTrue(codeIs.via.contains("code_keyword"))

        assertFalse(SmsRules.detectOtp("Your order 7283910 will be delivered today.").detected)
    }

    @Test
    fun flagsScamPatternsAndReasons() {
        val prize = SmsRules.analyze("FREE entry to win £1000! Text WIN to 87121 to receive entry", "")
        assertTrue(prize.ruleSpam)
        assertTrue(prize.ruleReasons.contains("prize_scam"))

        val kyc = SmsRules.analyze("Complete KYC update or account will be blocked: http://sbi-kyc-update.in", "AD-SBI-S")
        assertTrue(kyc.ruleSpam)
        assertTrue(kyc.ruleReasons.contains("kyc_link_scam"))
        assertTrue(kyc.urlHighRisk)

        val share = SmsRules.analyze("Your OTP is 4821 Share it with the bank executive now.", "AD-BANK-T")
        assertTrue(share.ruleSpam)
        assertTrue(share.otpDetected)
        assertTrue(share.otpShareRequest)
        assertTrue(share.ruleReasons.contains("otp_share_request"))

        val marker = SmsRules.analyze("Airtel Warning: SPAM | Loan approved instantly", "")
        assertTrue(marker.senderSpamMarker)
        assertTrue(marker.ruleSpam)
        assertTrue(marker.ruleReasons.contains("sender_spam_marker"))

        val r1 = SmsRules.analyze(
            "Rs.4,500.00 debited from A/c XX1234 on 19-May-26 to UPI/john@okhdfcbank. " +
                "Avl Bal: Rs.27,840.50. Not you? Call 18002586161. -HDFC Bank click here for spam - tinyurl.cc/scam",
            "VM-HDFCBK-T",
        )
        assertTrue(r1.ruleSpam)
        assertEquals(listOf("risky_url_with_context"), r1.ruleReasons)
        assertTrue(r1.senderTrusted)

        val benign = SmsRules.analyze("Your order has been delivered. Thank you.", "AD-SHOP-S")
        assertFalse(benign.ruleSpam)
        assertTrue(benign.ruleReasons.isEmpty())

        val normalBank = SmsRules.analyze(
            "Rs.2,000 debited from HDFC Bank A/c XX1234. Avl Bal Rs.15,000. " +
                "View statement at https://www.hdfcbank.com/statement",
            "VM-HDFCBK-T",
        )
        assertFalse(normalBank.ruleSpam)
        assertTrue(normalBank.ruleReasons.isEmpty())
        assertTrue(normalBank.trustedUrlPresent)
        assertFalse(normalBank.urlHighRisk)
    }
}
