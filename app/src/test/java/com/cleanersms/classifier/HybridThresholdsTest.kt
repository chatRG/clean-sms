package com.cleanersms.classifier

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HybridThresholdsTest {
    private val engine get() = ClassifierTestFixtures.engine

    @Test
    fun usesPrototypeContextThresholds() {
        assertEquals(0.95, HybridThresholds.forContext("banking_finance", false, "S"), 0.0)
        assertEquals(0.95, HybridThresholds.forContext("orders_delivery", false, "T"), 0.0)
        assertEquals(0.95, HybridThresholds.forContext("orders_delivery", true, "S"), 0.0)
        assertEquals(0.95, HybridThresholds.forContext("orders_delivery", true, "G"), 0.0)
        assertEquals(0.60, HybridThresholds.forContext("promotional", false, null), 0.0)
        assertEquals(0.60, HybridThresholds.forContext("orders_delivery", false, "P"), 0.0)
        assertEquals(0.90, HybridThresholds.forContext("personal", false, null), 0.0)
        assertEquals(0.30, HybridThresholds.forContext("orders_delivery", false, null), 0.0)
        assertEquals(0.30, HybridThresholds.forContext("govt_utility", false, "S"), 0.0)
    }

    @Test
    fun otpGuardBlocksModelFlagButRulesStillCatchOtpShareScams() {
        val otpRow = ClassifierTestFixtures.rowById("seed_009")
        val otp = engine.classify(otpRow["text"] as String, otpRow["sender"] as? String ?: "")
        assertTrue("expected a detected OTP", otp.otpDetected)
        assertTrue("fixture should exceed the base threshold", otp.score >= HybridThresholds.BASE)
        assertFalse("OTP must never be model-flagged", otp.modelSpam)
        assertFalse("OTP must not be suspected spam", otp.spamSuspected)
        assertEquals(0, otp.reasons.size)

        val shareRow = ClassifierTestFixtures.rowById("C3_otp_share")
        val share = engine.classify(shareRow["text"] as String, shareRow["sender"] as? String ?: "")
        assertTrue(share.otpDetected)
        assertTrue(share.ruleSpam)
        assertTrue(share.spamSuspected)
        assertTrue(share.otpShareRequest)
        assertTrue(share.reasons.contains("otp_share_request"))
        assertFalse(share.modelSpam)
    }

    @Test
    fun modelDecisionIsLimitedToHighConfidenceUnsolicitedSpam() {
        val promotional = ClassifierTestFixtures.rowById("R3_uci_free_entry")
        val result = engine.classify(promotional["text"] as String, promotional["sender"] as? String ?: "")
        assertTrue(result.ruleSpam)
        assertTrue(result.spamSuspected)
        assertFalse(result.modelSpam)
        assertTrue(result.reasons.contains("prize_scam"))

        // A model-only flag in the fixture must be an unsolicited spam_scam/promotional row that
        // clears its high-confidence model gate.
        val modelOnly = ClassifierTestFixtures.goldenRows.first {
            MiniJson.obj(it["hybrid"])["model_spam"] == true
        }
        val flagged = engine.classify(modelOnly["text"] as String, modelOnly["sender"] as? String ?: "")
        assertTrue(flagged.modelSpam)
        assertTrue(flagged.spamSuspected)
        assertTrue(flagged.reasons.contains("model_spam"))
        assertTrue(flagged.smsLensCategory == "spam_scam" || flagged.smsLensCategory == "promotional")
        val gate = if (flagged.smsLensCategory == "spam_scam") HybridThresholds.MODEL_SPAM_SCAM
        else HybridThresholds.MODEL_PROMOTIONAL
        assertTrue(flagged.score >= gate)

        // Categories outside spam_scam/promotional never get a model-only flag.
        for (row in ClassifierTestFixtures.goldenRows) {
            val res = engine.classify(row["text"] as String, row["sender"] as? String ?: "")
            if (res.smsLensCategory != "spam_scam" && res.smsLensCategory != "promotional") {
                assertFalse("${row["id"]} model-flagged outside unsolicited categories", res.modelSpam)
            }
        }
    }

    @Test
    fun bankingAndOtpContextsAreProtectedFromModelOnlyFlags() {
        // otp_security text with a high model score: protected even though score >= BASE.
        val cvv = ClassifierTestFixtures.rowById("S03_cvv_pin")
        val cvvResult = engine.classify(cvv["text"] as String, cvv["sender"] as? String ?: "")
        assertEquals("otp_security", cvvResult.smsLensCategory)
        assertTrue("fixture should exceed the base threshold", cvvResult.score >= HybridThresholds.BASE)
        assertFalse(cvvResult.modelSpam)
        assertFalse(cvvResult.spamSuspected)
        assertEquals(0, cvvResult.reasons.size)

        // banking_finance context is protected, and rules still catch bank-template phishing.
        val bank = engine.classify(
            "Rs.5,000.00 debited from A/c XX1234 on 02-Jan-27. Avl Bal: Rs.42,310.25. -HDFC Bank",
            "VM-HDFCBK-T",
        )
        assertFalse(bank.modelSpam)
        assertFalse(bank.spamSuspected)
        val phishing = engine.classify(
            "Rs.25,000.00 debited from A/c XX1234. Verify now: http://axisbank-verify.in/login",
            "VM-HDFCBK-T",
        )
        assertTrue(phishing.ruleSpam)
        assertTrue(phishing.spamSuspected)
        assertFalse(phishing.modelSpam)
    }
}
