package com.praveenpuglia.cleansms

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class IncomingSmsFieldsTest {
    @Test
    fun addressPrefersDisplayedAddressAndFallsBackToRaw() {
        assertEquals(
            "VM-HDFCBK-T",
            IncomingSmsFields.address("VM-HDFCBK-T", "+919****9999"),
        )
        assertEquals(
            "+919****9999",
            IncomingSmsFields.address(null, "+919****9999"),
        )
        assertEquals(
            "+919****9999",
            IncomingSmsFields.address("  ", "+919****9999"),
        )
        assertNull(IncomingSmsFields.address(null, null))
    }

    @Test
    fun bodyJoinsAllPartsAndNormalizesFormFeeds() {
        assertEquals(
            "Your OTP is 123456",
            IncomingSmsFields.body(listOf("Your OTP is ", "123456")),
        )
        assertEquals(
            "line1\nline2",
            IncomingSmsFields.body(listOf("line1\u000Cline2")),
        )
        assertEquals("", IncomingSmsFields.body(listOf(null, "")))
    }

    @Test
    fun subscriptionIdPrefersValidPrimaryThenLegacyThenMissing() {
        val valid: (Int) -> Boolean = { it >= 0 }

        assertEquals(2, IncomingSmsFields.subscriptionId(primary = 2, legacy = 1, isValid = valid))
        assertEquals(1, IncomingSmsFields.subscriptionId(primary = -1, legacy = 1, isValid = valid))
        assertNull(IncomingSmsFields.subscriptionId(primary = -1, legacy = -2, isValid = valid))
    }
}
