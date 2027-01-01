package com.praveenpuglia.cleansms

import android.content.ClipboardManager
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.test.platform.app.InstrumentationRegistry
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SettingsLayoutTest {
    @get:Rule
    val composeRule = createEmptyComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun themeAndFontSegmentedRowsHaveTheSameHeight() {
        ActivityScenario.launch<SettingsActivity>(SettingsActivity.intent(context, SettingsSection.APPEARANCE)).use {
            val theme = composeRule.onNodeWithText("Light").getBoundsInRoot()
            val font = composeRule.onAllNodesWithText("Hello!").onFirst().getBoundsInRoot()
            assertEquals((theme.bottom - theme.top).value, (font.bottom - font.top).value, 0.5f)
        }
    }

    @Test
    fun aSettingsHelpButtonExplainsItWithoutSwitchingIt() {
        ActivityScenario.launch<SettingsActivity>(SettingsActivity.intent(context, SettingsSection.INBOX)).use {
            val row = composeRule.onNodeWithTag(SettingsTestTags.GROUP_SENDERS)
            row.performScrollTo().assertIsOn()
            composeRule.onNodeWithContentDescription("Help with Group by sender").performClick()
            composeRule.onNodeWithText("Your messages aren't changed", substring = true).assertIsDisplayed()
            composeRule.onNodeWithText("OK").performClick()
            row.assertIsOn()
        }
    }

    @Test
    fun theMainScreenOpensEachSectionAndShowsWhatChangedThere() {
        val feature = ExperimentalFeature.HIGHLIGHTS
        AppSettings.setFeatureEnabled(context, feature, true)
        try {
            ActivityScenario.launch(SettingsActivity::class.java).use {
                SettingsSection.entries.forEach { section ->
                    composeRule.onNodeWithTag(SettingsTestTags.section(section)).performScrollTo().performClick()
                    composeRule.waitUntil(5_000) { composeRule.onAllNodesWithTag(SettingsTestTags.section(section)).fetchSemanticsNodes().isEmpty() }
                    composeRule.onNodeWithText(context.getString(section.title)).assertIsDisplayed()
                    if (section == SettingsSection.EXPERIMENTAL) composeRule.onNodeWithTag(SettingsTestTags.feature(feature)).performClick()
                    composeRule.onNodeWithContentDescription("Back").performClick()
                    composeRule.waitUntil(5_000) { composeRule.onAllNodesWithTag(SettingsTestTags.section(section)).fetchSemanticsNodes().isNotEmpty() }
                }
                composeRule.onNodeWithText(context.getString(R.string.settings_summary_highlights_off)).assertExists()
            }
        } finally {
            AppSettings.setFeatureEnabled(context, feature, true)
        }
    }

    @Test
    fun mainScreenOpensTrashAndBlocked() {
        ActivityScenario.launch(SettingsActivity::class.java).use {
            composeRule.onNodeWithTag(SettingsTestTags.TRASH).performScrollTo().performClick()
            composeRule.waitUntil(5_000) { composeRule.onAllNodesWithTag(SettingsTestTags.TRASH).fetchSemanticsNodes().isEmpty() }
            composeRule.onNodeWithText(context.getString(R.string.trash_title)).assertIsDisplayed()
            composeRule.onNodeWithContentDescription("Back").performClick()
            composeRule.waitUntil(5_000) { composeRule.onAllNodesWithTag(SettingsTestTags.TRASH).fetchSemanticsNodes().isNotEmpty() }

            composeRule.onNodeWithTag(SettingsTestTags.BLOCKED).performScrollTo().performClick()
            composeRule.waitUntil(5_000) { composeRule.onAllNodesWithTag(SettingsTestTags.BLOCKED).fetchSemanticsNodes().isEmpty() }
            composeRule.onNodeWithText(context.getString(R.string.blocked_title)).assertIsDisplayed()
            composeRule.onNodeWithContentDescription("Back").performClick()
            composeRule.waitUntil(5_000) { composeRule.onAllNodesWithTag(SettingsTestTags.BLOCKED).fetchSemanticsNodes().isNotEmpty() }
        }
    }

    @Test
    fun mainScreenOpensStats() {
        ActivityScenario.launch(SettingsActivity::class.java).use {
            composeRule.onNodeWithTag(SettingsTestTags.STATS).performScrollTo().assertIsDisplayed().performClick()
            composeRule.waitUntil(5_000) { composeRule.onAllNodesWithTag(SettingsTestTags.STATS).fetchSemanticsNodes().isEmpty() }
            composeRule.waitUntil(5_000) { composeRule.onAllNodesWithText("Stats for nerds").fetchSemanticsNodes().isNotEmpty() }
            composeRule.onNodeWithText("Stats for nerds").assertIsDisplayed()
        }
    }

    @Test
    fun tipShowsTheUpiQrCodeAndCopiesTheUpiId() {
        ActivityScenario.launch(SettingsActivity::class.java).use { scenario ->
            composeRule.onNodeWithText("Support Clean SMS").performScrollTo().performClick()
            composeRule.onNodeWithContentDescription("UPI QR code for cleansms@axl").assertIsDisplayed()

            composeRule.onNodeWithText("Copy UPI ID").performClick()
            composeRule.onNodeWithContentDescription("UPI QR code for cleansms@axl").assertDoesNotExist()
            scenario.onActivity { activity ->
                val clip = activity.getSystemService(ClipboardManager::class.java).primaryClip
                assertEquals("cleansms@axl", clip?.getItemAt(0)?.text?.toString())
            }
        }
    }
}
