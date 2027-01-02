package com.cleanersms.blocklist

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BlockListImportTest {
    private fun parsed(vararg entries: String, invalid: Int = 0) = ParsedBlockList(entries.toList(), invalid)
    private val identity: (String) -> String = { it }

    @Test
    fun addsNewKeysAndCountsExistingAndRepeatedEntries() {
        val plan = BlockListImport.plan(
            parsed = parsed("VM-A-S", "VM-B-S", "VM-A-S", "VM-C-S"),
            existing = setOf("VM-B-S"),
            keyOf = identity,
        )
        assertEquals(listOf("VM-A-S", "VM-C-S"), plan.add)
        assertEquals(1, plan.alreadyBlocked)
        assertEquals(1, plan.duplicates)
        assertEquals(0, plan.invalid)
        assertEquals(4, plan.valid)
        assertEquals(2, plan.skipped)
    }

    @Test
    fun repeatedBlockedEntriesCountAsDuplicatesNotAsNew() {
        val plan = BlockListImport.plan(
            parsed = parsed("VM-B-S", "VM-B-S"),
            existing = setOf("VM-B-S"),
            keyOf = identity,
        )
        assertEquals(emptyList<String>(), plan.add)
        assertEquals(1, plan.alreadyBlocked)
        assertEquals(1, plan.duplicates)
        assertEquals(2, plan.skipped)
    }

    @Test
    fun phoneVariantsCollapseThroughTheKeyFunction() {
        val keyOf: (String) -> String = { "+" + it.filter(Char::isDigit).takeLast(10) }
        val list = BlockListParser.parse("+91 90000 12345\n+919000012345\n90000 12345")
        val plan = BlockListImport.plan(list, existing = emptySet(), keyOf = keyOf)
        assertEquals(listOf("+9000012345"), plan.add)
        assertEquals(2, plan.duplicates)
        assertEquals(0, plan.alreadyBlocked)
    }

    @Test
    fun checksExistingRulesWithTheCurrentMatcher() {
        val existing = setOf("VM-HDFCBK-S")
        val list = parsed("JD-HDFCBK-S", "VM-HDFCBK-T")
        val grouping: (String) -> String = { if (it.startsWith("JD-") || it.startsWith("VM-")) "HDFCBK-" + it.substringAfterLast('-') else it }

        val grouped = BlockListImport.plan(list, existing, keyOf = identity, match = grouping)
        assertEquals(listOf("VM-HDFCBK-T"), grouped.add)
        assertEquals(1, grouped.alreadyBlocked)
        assertEquals(0, grouped.duplicates)

        val ungrouped = BlockListImport.plan(list, existing, keyOf = identity)
        assertEquals(listOf("JD-HDFCBK-S", "VM-HDFCBK-T"), ungrouped.add)
        assertEquals(0, ungrouped.alreadyBlocked)
    }

    @Test
    fun countsInvalidFieldsSeparatelyFromValidEntries() {
        val list = BlockListParser.parse("VM-HDFCBK-S\nnot a sender\n!!\n+91 90000 12345")
        val plan = BlockListImport.plan(list, existing = emptySet(), keyOf = identity)
        assertEquals(listOf("VM-HDFCBK-S", "+919000012345"), plan.add)
        assertEquals(2, plan.invalid)
        assertEquals(0, plan.skipped)
        assertEquals(2, plan.valid)
        assertEquals(0, plan.alreadyBlocked)
        assertEquals(0, plan.duplicates)
    }

    @Test
    fun emptyListPlansNothing() {
        val plan = BlockListImport.plan(ParsedBlockList(emptyList(), invalid = 0), existing = setOf("VM-A"), keyOf = identity)
        assertTrue(plan.add.isEmpty())
        assertEquals(0, plan.valid)
        assertEquals(0, plan.skipped)
    }

    @Test
    fun keysAddedAreTheNormalizedKeysNotRawEntries() {
        val keyOf: (String) -> String = { raw -> if (raw.any(Char::isLetter)) raw else "+$raw" }
        val list = parsed("9000012345", "VM-A-S")
        val plan = BlockListImport.plan(list, existing = setOf("+9000012345"), keyOf = keyOf)
        assertEquals(listOf("VM-A-S"), plan.add)
        assertEquals(1, plan.alreadyBlocked)
    }
}
