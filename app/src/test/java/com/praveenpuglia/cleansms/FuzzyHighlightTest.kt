package com.praveenpuglia.cleansms

import org.junit.Assert.assertEquals
import org.junit.Test

class FuzzyHighlightTest {
    @Test
    fun literalMatchesCoverEveryCaseInsensitiveOccurrence() {
        assertEquals(listOf(0..2, 4..6, 8..10), FuzzySearch.highlightRanges("OTP otp OtP", "otp"))
        assertEquals(emptyList<IntRange>(), FuzzySearch.highlightRanges("message", " "))
        assertEquals(emptyList<IntRange>(), FuzzySearch.highlightRanges("message", "xyz"))
    }

    @Test
    fun fuzzyMatchHighlightsTheGreedySubsequence() {
        // a(0) m(1) z(3) n(5): letters in order, with the runs merged
        assertEquals(listOf(0..1, 3..3, 5..5), FuzzySearch.highlightRanges("amazon delivery", "amzn"))
        // A typo-dropped query still matches as a subsequence of "message"
        assertEquals(listOf(0..3, 5..6), FuzzySearch.highlightRanges("message", "messge"))
    }

    @Test
    fun multiWordQueriesHighlightEachWordWhenThePhraseIsNotLiteral() {
        assertEquals(listOf(5..7, 9..12), FuzzySearch.highlightRanges("Your OTP code", "code otp"))
        assertEquals(listOf(5..12), FuzzySearch.highlightRanges("Your OTP code", "otp code"))
    }

    @Test
    fun shortQueriesDoNotFuzzyMatch() {
        // Fuzzy scoring only kicks in from three characters
        assertEquals(emptyList<IntRange>(), FuzzySearch.highlightRanges("message", "mg"))
    }
}
