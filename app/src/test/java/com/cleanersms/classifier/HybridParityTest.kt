package com.cleanersms.classifier

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/**
 * Regression parity against golden_hybrid.jsonl.gz (adversarial 47 incl. R1-R4, hard negatives
 * 150, stress 31, UCI and CloveAI samples, plus two Hindi probes).
 *
 * smslens and the hashed score must match the Python/Node prototype exactly. The rules and
 * hybrid sections were refreshed after tightening the bank-safe policy (trusted `.bank.in`/
 * `.sbi`/`.gov.in`/`.nic.in` suffixes and bank domains, narrower suspicious-host tokens, highRisk
 * requiring real risk, KYC/utility rules requiring a risky link, transactional model guard); the
 * reviewer examples and adversarial/hard-negative sets still hold.
 */
class HybridParityTest {
    private val engine get() = ClassifierTestFixtures.engine
    private val rows get() = ClassifierTestFixtures.goldenRows

    private val results: Map<String, HybridResult> by lazy {
        rows.associate { row ->
            val id = row["id"] as String
            val text = row["text"] as String
            val sender = row["sender"] as? String ?: ""
            id to engine.classify(text, sender)
        }
    }

    @Test
    fun fixtureCoversRequiredSets() {
        val datasets = rows.groupingBy { it["dataset"] as String }.eachCount()
        assertEquals(47, datasets["adversarial"])
        assertEquals(150, datasets["hardneg"])
        assertEquals(31, datasets["stress"])
        assertEquals(2, datasets["extra"])
        assertEquals(278, rows.size)
        val ids = rows.map { it["id"] as String }.toSet()
        assertTrue(ids.containsAll(listOf("R1_hdfc_tail", "R2_axis_verify", "R3_uci_free_entry", "R4_kyc_expiry")))
    }

    @Test
    fun smsLensMatchesNodePrototype() {
        for (row in rows) {
            val id = row["id"] as String
            val expected = MiniJson.obj(row["sms"])
            val actual = results.getValue(id).smsLens
            assertEquals("$id category", expected["category"], actual.category)
            assertEquals("$id priority", expected["priority"], actual.priority)
            assertEquals("$id uncertain", expected["is_uncertain"], actual.isUncertain)
            assertEquals("$id secondary", expected["secondary_category"], actual.secondaryCategory)
            assertClose("$id confidence", expected.double("confidence"), actual.confidence, 1e-3)
            val expectedSecondary = expected["secondary_confidence"]
            if (expectedSecondary == null) {
                assertEquals("$id secondary confidence", null, actual.secondaryConfidence)
            } else {
                assertClose("$id secondary confidence", (expectedSecondary as Number).toDouble(), actual.secondaryConfidence!!, 1e-3)
            }
            val expectedScores = MiniJson.obj(expected["scores"])
            assertEquals("$id score keys", expectedScores.keys, actual.scores.keys)
            for ((name, value) in expectedScores) {
                assertClose("$id score $name", (value as Number).toDouble(), actual.scores.getValue(name), 1e-3)
            }
            assertEquals("$id signals", expected.stringList("signals"), actual.signals)
        }
    }

    @Test
    fun hashedModelMatchesSklearnPrototype() {
        for (row in rows) {
            val id = row["id"] as String
            val expected = (row["hashed"] as Number).toDouble()
            val actual = results.getValue(id).score
            assertClose("$id hashed", expected, actual, 1e-3)
        }
    }

    @Test
    fun rulesMatchTightenedPolicyFixtureExactly() {
        for (row in rows) {
            val id = row["id"] as String
            val expected = MiniJson.obj(row["rules"])
            val actual = results.getValue(id).rules
            assertEquals("$id rule_spam", expected["rule_spam"], actual.ruleSpam)
            assertEquals("$id rule_reasons", expected.stringList("rule_reasons"), actual.ruleReasons)
            assertEquals("$id sender_kind", expected["sender_kind"], actual.senderKind)
            val expectedDlt = MiniJson.obj(expected["dlt"])
            assertEquals("$id is_dlt", expectedDlt["is_dlt"], actual.dlt.isDlt)
            assertEquals("$id operator", expectedDlt["operator"], actual.dlt.operator)
            assertEquals("$id brand_code", expectedDlt["brand_code"], actual.dlt.brandCode)
            assertEquals("$id suffix", expectedDlt["suffix"], actual.dlt.suffix)
            assertEquals("$id sender_trusted", expected["sender_trusted"], actual.senderTrusted)
            assertEquals("$id sender_promo", expected["sender_promo"], actual.senderPromo)
            assertEquals("$id sender_govt", expected["sender_govt"], actual.senderGovt)
            assertEquals("$id sender_spam_marker", expected["sender_spam_marker"], actual.senderSpamMarker)
            assertEquals("$id otp_detected", expected["otp_detected"], actual.otpDetected)
            assertEquals("$id otp_via", expected.stringList("otp_via"), actual.otpVia)
            assertEquals("$id otp_share", expected["otp_share_request"], actual.otpShareRequest)
            assertEquals("$id url_count", expected.int("url_count"), actual.urlCount)
            assertEquals("$id url_high_risk", expected["url_high_risk"], actual.urlHighRisk)
            assertClose("$id url_risk_max", expected.double("url_risk_max"), actual.urlRiskMax, 1e-3)
            assertEquals("$id url_reasons", expected.stringList("url_reasons"), actual.urlReasons)
            assertEquals("$id trusted_url", expected["trusted_url_present"], actual.trustedUrlPresent)
            assertEquals("$id untrusted_url", expected["untrusted_url_present"], actual.untrustedUrlPresent)
            assertEquals("$id bank_claim", expected["bank_claim"], actual.bankClaim)
            val expectedCues = MiniJson.obj(expected["cues"]).mapValues { it.value as Boolean }
            assertEquals("$id cues", expectedCues, actual.cues)
            val expectedUrls = (expected["urls"] as List<*>).map { MiniJson.obj(it) }
            assertEquals("$id urls size", expectedUrls.size, actual.urls.size)
            for (i in expectedUrls.indices) {
                val e = expectedUrls[i]
                val a = actual.urls[i]
                assertEquals("$id url$i host", e["host"], a.host)
                assertEquals("$id url$i path", e["path"], a.path)
                assertEquals("$id url$i scheme", e["scheme"], a.scheme)
                assertEquals("$id url$i trusted", e["trusted"], a.trusted)
                assertEquals("$id url$i example", e["example"], a.example)
                assertEquals("$id url$i shortener", e["shortener"], a.shortener)
                assertEquals("$id url$i ip", e["ip"], a.ip)
                assertEquals("$id url$i punycode", e["punycode"], a.punycode)
                assertEquals("$id url$i tld", e["tld"], a.tld)
                assertEquals("$id url$i suspicious_tld", e["suspicious_tld"], a.suspiciousTld)
                assertEquals("$id url$i lookalike", e["lookalike_brand"], a.lookalikeBrand)
                assertEquals("$id url$i suspicious_host", e["suspicious_host_name"], a.suspiciousHostName)
                assertEquals("$id url$i brand_in_path", e["brand_in_path"], a.brandInPath)
                assertEquals("$id url$i reasons", e.stringList("reasons"), a.reasons)
                assertClose("$id url$i risk", e.double("risk_score"), a.riskScore, 1e-3)
                assertEquals("$id url$i high_risk", e["high_risk"], a.highRisk)
            }
        }
    }

    @Test
    fun hybridFlagsMatchFixtureOnEveryGoldenRow() {
        for (row in rows) {
            val id = row["id"] as String
            val expected = MiniJson.obj(row["hybrid"])
            val actual = results.getValue(id)
            assertEquals("$id hybrid spam", expected["spam"], actual.spamSuspected)
            assertEquals("$id model_spam", expected["model_spam"], actual.modelSpam)
            val threshold = expected["threshold"]
            when (threshold) {
                "rule" -> {
                    assertTrue("$id rule expected", actual.ruleSpam)
                    assertTrue("$id must be spam", actual.spamSuspected)
                }
                "otp_guard" -> {
                    assertFalse("$id rule not expected", actual.ruleSpam)
                    assertTrue("$id otp expected", actual.otpDetected)
                    assertFalse("$id otp must not be model-flagged", actual.modelSpam)
                    assertFalse("$id otp must not be spam", actual.spamSuspected)
                }
                else -> assertClose("$id threshold", (threshold as Number).toDouble(), actual.threshold, 1e-9)
            }
        }
    }

    @Test
    fun reviewerExamplesAreFlaggedAndLegitSetsAreNot() {
        for (id in listOf("R1_hdfc_tail", "R2_axis_verify", "R3_uci_free_entry", "R4_kyc_expiry")) {
            assertTrue("$id should be suspected spam", results.getValue(id).spamSuspected)
        }
        for (row in rows.filter { it["dataset"] == "hardneg" }) {
            val id = row["id"] as String
            assertFalse("$id hard negative unexpectedly flagged", results.getValue(id).spamSuspected)
        }
        val adversarial = rows.filter { it["dataset"] == "adversarial" }
        for (row in adversarial) {
            val id = row["id"] as String
            val spam = (row["y"] as Number).toInt() == 1
            assertEquals("$id adversarial decision", spam, results.getValue(id).spamSuspected)
        }
        val stressSpam = rows.filter { it["dataset"] == "stress" && (it["y"] as Number).toInt() == 1 }
        val stressHam = rows.filter { it["dataset"] == "stress" && (it["y"] as Number).toInt() == 0 }
        // Deliberate precision policy trade-off from 18 to 16:
        //  - S03_cvv_pin is smsLens otp_security (bank/card security context) and is no longer
        //    model-only flagged; its text has no deterministic rule hit.
        //  - S07_toll_click relied solely on the generic "pay" host token + http; generic host
        //    tokens were removed, so the URL is no longer high risk on its own.
        assertEquals(16, stressSpam.count { results.getValue(it["id"] as String).spamSuspected })
        assertFalse(results.getValue("S03_cvv_pin").modelSpam)
        assertFalse(results.getValue("S07_toll_click").spamSuspected)
        assertEquals(0, stressHam.count { results.getValue(it["id"] as String).spamSuspected })
        // Hashed model alone on R1-R4, matching REPORT.md.
        assertClose("R1 model", 0.163, results.getValue("R1_hdfc_tail").score, 0.002)
        assertClose("R2 model", 0.946, results.getValue("R2_axis_verify").score, 0.002)
        assertClose("R3 model", 0.949, results.getValue("R3_uci_free_entry").score, 0.002)
        assertClose("R4 model", 0.980, results.getValue("R4_kyc_expiry").score, 0.002)
    }

    private fun assertClose(message: String, expected: Double, actual: Double, tolerance: Double) {
        assertTrue("$message expected $expected but was $actual", abs(expected - actual) <= tolerance)
    }
}
