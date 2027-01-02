package com.cleanersms.blocklist

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BlockListParserTest {
    @Test
    fun parsesValuesSeparatedByLinesCommasSemicolonsAndTabs() {
        val parsed = BlockListParser.parse("VM-HDFCBK-S\n+91 98765 43210, AD-SBIINB-S; AXISBK\tHDFCBK")
        assertEquals(listOf("VM-HDFCBK-S", "+919876543210", "AD-SBIINB-S", "AXISBK", "HDFCBK"), parsed.entries)
        assertEquals(0, parsed.invalid)
    }

    @Test
    fun stripsFormattingFromPhoneNumbers() {
        val parsed = BlockListParser.parse("(022) 2654-3210\n+1 (555) 010-0051\n98765-43210\n987.654.3210\n56161")
        assertEquals(listOf("02226543210", "+15550100051", "9876543210", "9876543210", "56161"), parsed.entries)
        assertEquals(0, parsed.invalid)
    }

    @Test
    fun keepsAlphanumericSenderIdsAndCase() {
        val parsed = BlockListParser.parse("VM-HDFCBK-S\nICICI_BK\nHDFCBK\nvm-hdfcbk-p")
        assertEquals(listOf("VM-HDFCBK-S", "ICICI_BK", "HDFCBK", "vm-hdfcbk-p"), parsed.entries)
        assertEquals(0, parsed.invalid)
    }

    @Test
    fun parsesQuotedCsvFieldsIncludingCommasInsideQuotes() {
        val parsed = BlockListParser.parse(
            "\"VM-HDFCBK-S\",\"+91 98765 43210\"\n\"HDFC Bank\",\"AD-HDFCBK-P\"\n\"SMITH, JOHN\";\"AXISBK\"",
        )
        assertEquals(listOf("VM-HDFCBK-S", "+919876543210", "AD-HDFCBK-P", "AXISBK"), parsed.entries)
        assertEquals(2, parsed.invalid)
    }

    @Test
    fun ignoresBlankLinesBomAndHeaderLabels() {
        val parsed = BlockListParser.parse("\uFEFFNumber,Phone\r\n\r\n , ; \n\"Sender ID\"\n\t\nVM-HDFCBK-S")
        assertEquals(listOf("VM-HDFCBK-S"), parsed.entries)
        assertEquals(0, parsed.invalid)
    }

    @Test
    fun countsFieldsThatAreNotPhoneNumbersOrSenderIds() {
        val parsed = BlockListParser.parse(
            "hello world\n12\n1234567890123456\n+\nabc\$def\n**\nuser@example.com\n123-abc 456",
        )
        assertTrue(parsed.entries.isEmpty())
        assertEquals(8, parsed.invalid)
    }

    @Test
    fun plusIsOnlyAllowedBeforeTheDigits() {
        val parsed = BlockListParser.parse("+91 98765 43210\n(+91) 98765 43210\n91+98765 43210\n++91 98765 43210")
        assertEquals(listOf("+919876543210", "+919876543210"), parsed.entries)
        assertEquals(2, parsed.invalid)
    }

    @Test
    fun emptyAndSeparatorOnlyInputHasNothingToImport() {
        val parsed = BlockListParser.parse("  \n\n,,,;;\t\r\n")
        assertTrue(parsed.entries.isEmpty())
        assertEquals(0, parsed.invalid)
    }

    @Test
    fun handlesTabsAndWindowsLineEndings() {
        val parsed = BlockListParser.parse("VM-HDFCBK-S\tAD-SBIINB-S\r\nAXISBK;HDFCBK\r\n")
        assertEquals(listOf("VM-HDFCBK-S", "AD-SBIINB-S", "AXISBK", "HDFCBK"), parsed.entries)
        assertEquals(0, parsed.invalid)
    }
}
