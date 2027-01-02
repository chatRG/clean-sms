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
    fun modelDecisionFollowsContextThresholdAndReportsModelReason() {
        val promotional = ClassifierTestFixtures.rowById("R3_uci_free_entry")
        val result = engine.classify(promotional["text"] as String, promotional["sender"] as? String ?: "")
        assertTrue(result.ruleSpam)
        assertTrue(result.spamSuspected)
        assertFalse(result.modelSpam)
        assertTrue(result.reasons.contains("prize_scam"))

        // A generic UCI spam row without rule hits is flagged by the model at the base threshold.
        val modelOnly = ClassifierTestFixtures.goldenRows.first {
            MiniJson.obj(it["hybrid"])["model_spam"] == true
        }
        val flagged = engine.classify(modelOnly["text"] as String, modelOnly["sender"] as? String ?: "")
        assertTrue(flagged.modelSpam)
        assertTrue(flagged.spamSuspected)
        assertTrue(flagged.reasons.contains("model_spam"))
        assertTrue(flagged.score >= flagged.threshold)
    }
}
