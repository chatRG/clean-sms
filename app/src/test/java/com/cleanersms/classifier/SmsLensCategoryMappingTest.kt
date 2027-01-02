package com.cleanersms.classifier

import com.cleanersms.MessageCategory
import org.junit.Assert.assertEquals
import org.junit.Test

class SmsLensCategoryMappingTest {
    @Test
    fun mapsSmsLensLabelsToAppCategories() {
        listOf(
            "otp_security" to MessageCategory.TRANSACTIONAL,
            "banking_finance" to MessageCategory.TRANSACTIONAL,
            "personal" to MessageCategory.PERSONAL,
            "orders_delivery" to MessageCategory.SERVICE,
            "govt_utility" to MessageCategory.GOVERNMENT,
            "promotional" to MessageCategory.PROMOTIONAL,
            "spam_scam" to MessageCategory.PROMOTIONAL,
        ).forEach { (label, expected) ->
            assertEquals(label, expected, SmsLensCategoryMapping.toMessageCategory(label))
        }
        assertEquals(MessageCategory.UNKNOWN, SmsLensCategoryMapping.toMessageCategory("something_else"))
    }

    @Test
    fun smsLensRuntimeClassifiesIndianFixtures() {
        val classifier = ClassifierTestFixtures.smsLensClassifier
        val promo = classifier.classify("Exclusive limited time offer: get 50% off this sale", "ALPHAOFFER")
        assertEquals("promotional", promo.category)
        assertEquals("low", promo.priority)
        val txn = classifier.classify("Your payment transaction receipt and account balance", "ALPHATXN")
        assertEquals("banking_finance", txn.category)
        assertEquals("high", txn.priority)
        assertEquals("phone", classifier.parseSender("+919876543210").kind)
        assertEquals("dlt_legacy", classifier.parseSender("VM-HDFCBK").kind)
        assertEquals("dlt_suffix", classifier.parseSender("VM-HDFCBK-T").kind)
        assertEquals("dlt_num_promo", classifier.parseSender("VM-123456-P").kind)
    }
}
