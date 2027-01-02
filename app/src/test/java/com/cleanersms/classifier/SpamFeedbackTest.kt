package com.cleanersms.classifier

import com.cleanersms.MessageCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SpamFeedbackTest {
    private class Memory {
        val store = mutableMapOf<String, Set<String>>()
        fun feedback() = SpamFeedback(
            read = { key -> store[key].orEmpty() },
            write = { key, values -> store[key] = values.toSet() },
        )
    }

    @Test
    fun dismissHidesOnlyThatMessageForThatSender() {
        val memory = Memory()
        val feedback = memory.feedback()
        val fingerprint = SpamFeedback.fingerprint("AD-OFFER-P", "Win a prize now")
        assertFalse(feedback.isDismissed("AD-OFFER-P", fingerprint))

        feedback.dismiss("AD-OFFER-P", fingerprint)
        assertTrue(feedback.isDismissed("AD-OFFER-P", fingerprint))
        assertFalse(feedback.isDismissed("AD-OTHER-P", fingerprint))
        assertFalse(feedback.isDismissed("AD-OFFER-P", SpamFeedback.fingerprint("AD-OFFER-P", "A different message")))
        assertNotEquals(fingerprint, SpamFeedback.fingerprint("AD-OTHER-P", "Win a prize now"))
    }

    @Test
    fun fingerprintIsStableAndAddressIsTrimmed() {
        assertEquals(
            SpamFeedback.fingerprint("AD-X", "hello"),
            SpamFeedback.fingerprint("  AD-X  ", "hello"),
        )
        assertEquals(32, SpamFeedback.fingerprint("AD-X", "hello").length)
        assertEquals("dismissed:AD-X", SpamFeedback.keyFor("  AD-X  "))
    }

    @Test
    fun keepsAtMostTheConfiguredNumberOfFingerprintsPerAddress() {
        val memory = Memory()
        val feedback = memory.feedback()
        repeat(SpamFeedback.MAX_PER_ADDRESS + 8) { feedback.dismiss("AD-X", "fp%02d".format(it)) }
        val stored = memory.store["dismissed:AD-X"].orEmpty()
        assertEquals(SpamFeedback.MAX_PER_ADDRESS, stored.size)
        assertTrue(stored.contains("fp%02d".format(SpamFeedback.MAX_PER_ADDRESS + 7)))
    }

    @Test
    fun cacheEvictsLeastRecentlyUsedEntries() {
        val cache = SpamCache(2)
        fun eval(score: Double) = SpamEvaluation(false, score, emptyList(), MessageCategory.UNKNOWN)
        cache.put("a", eval(0.1))
        cache.put("b", eval(0.2))
        assertEquals(0.1, cache.get("a")!!.score, 0.0)
        cache.put("c", eval(0.3))
        assertNull(cache.get("b"))
        assertTrue(cache.get("a") != null)
        assertTrue(cache.get("c") != null)
        assertEquals(2, cache.size())
    }
}
