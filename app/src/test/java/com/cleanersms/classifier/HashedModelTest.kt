package com.cleanersms.classifier

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HashedModelTest {
    @Test
    fun murmurHashMatchesSklearnReferenceValues() {
        assertEquals(613153351, MurmurHash3.hash32("hello".toByteArray(), 0))
        assertEquals(288187572, MurmurHash3.hash32("otp".toByteArray(), 0))
        assertEquals(269551495, MurmurHash3.hash32("é".toByteArray(), 0))
        assertEquals(-738422000, MurmurHash3.hash32("क".toByteArray(), 0))
        assertEquals(893995894, MurmurHash3.hash32("__url__".toByteArray(), 0))
        assertEquals(1033158525, MurmurHash3.hash32("a b".toByteArray(), 0))
    }

    @Test
    fun bucketsUseAbsoluteHashModuloBucketCount() {
        assertEquals(613153351 % 16384, HashedSpamModel.bucketFor("hello", 16384))
        assertEquals(288187572 % 32768, HashedSpamModel.bucketFor("otp", 32768))
        assertTrue(HashedSpamModel.bucketFor("क", 32768) >= 0)
    }

    @Test
    fun preprocessingMatchesSklearnLowercaseAndUnicodeAccentStripping() {
        assertEquals("hello world", HashedSpamModel.preprocess("Héllo WORLD"))
        assertEquals("cafe", HashedSpamModel.stripAccentsUnicode("café"))
        assertEquals("करत", HashedSpamModel.stripAccentsUnicode("करत"))
        assertEquals(listOf("hello", "world", "12345678", "x_y"), HashedSpamModel.wordTokens("hello, world! a-b 12345678 x_y"))
        assertEquals(listOf("a", "b", "c"), HashedSpamModel.splitPythonWhitespace(" a  b\nc\t"))
    }

    @Test
    fun charWbNgramsMatchSklearnPaddingAndLengthRules() {
        assertEquals(listOf(" a "), HashedSpamModel.charWbNgrams("a", 3, 5))
        assertEquals(listOf(" ab", "ab ", " ab "), HashedSpamModel.charWbNgrams("ab", 3, 5))
        assertEquals(listOf(" ab", "abc", "bc "), HashedSpamModel.charWbNgrams("abc", 3, 3))
        assertEquals(listOf(" a ", " b "), HashedSpamModel.charWbNgrams("a b", 3, 3))
    }

    @Test
    fun probabilityIsBoundedAndMonotonicForObviousSpam() {
        val model = ClassifierTestFixtures.engine
        val spam = model.classify("FREE entry to win £1000! Text WIN to 87121 to claim your prize now").score
        val ham = model.classify("Your order has been delivered. Thank you for shopping with us.").score
        assertTrue(spam in 0.0..1.0)
        assertTrue(ham in 0.0..1.0)
        assertTrue("spam=$spam ham=$ham", spam > ham)
    }
}
