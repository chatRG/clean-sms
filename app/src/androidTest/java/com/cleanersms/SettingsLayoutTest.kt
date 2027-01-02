package com.cleanersms

import android.content.Context
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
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
import com.cleanersms.ui.legal.LegalDocument
import com.cleanersms.ui.legal.LegalTestTags
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days

@RunWith(AndroidJUnit4::class)
class SettingsLayoutTest {
    @get:Rule
    val composeRule = createEmptyComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun themeSelectorIsOnTheMainSettingsScreen() {
        ActivityScenario.launch(SettingsActivity::class.java).use {
            composeRule.onNodeWithText("Light").performScrollTo().assertIsDisplayed()
            composeRule.onNodeWithText("Dark").performScrollTo().assertIsDisplayed()
            composeRule.onNodeWithText("System").performScrollTo().assertIsDisplayed()
            composeRule.onNodeWithText("Font").assertDoesNotExist()
        }
    }

    @Test
    fun otpAutoDeleteControlsApplyInlineWithoutADialog() {
        val prefs = context.getSharedPreferences("CleanSmsPrefs", Context.MODE_PRIVATE)
        prefs.edit().putLong("otp_auto_delete_after_ms", 0L).remove("otp_cleanup_watermark").commit()
        try {
            ActivityScenario.launch<SettingsActivity>(SettingsActivity.intent(context, SettingsSection.INBOX)).use {
                composeRule.onNodeWithTag(SettingsTestTags.OTP_AUTO_DELETE).performScrollTo().assertIsDisplayed()
                composeRule.onNodeWithTag(SettingsTestTags.OTP_AUTO_DELETE_SWITCH).assertIsOff()
                composeRule.onAllNodesWithTag(SettingsTestTags.otpAutoDeleteStop(24)).assertCountEquals(0)

                composeRule.onNodeWithTag(SettingsTestTags.OTP_AUTO_DELETE_SWITCH).performClick()
                composeRule.onNodeWithTag(SettingsTestTags.OTP_AUTO_DELETE_SWITCH).assertIsOn()
                composeRule.waitUntil(5_000) {
                    composeRule.onAllNodesWithTag(SettingsTestTags.otpAutoDeleteStop(24)).fetchSemanticsNodes().isNotEmpty()
                }
                composeRule.onNodeWithTag(SettingsTestTags.otpAutoDeleteStop(24)).assertIsSelected()
                assertEquals(1.days, AppSettings.getOtpAutoDeleteAfter(context))

                composeRule.onNodeWithTag(SettingsTestTags.otpAutoDeleteStop(7 * 24)).performScrollTo().performClick()
                composeRule.onNodeWithTag(SettingsTestTags.otpAutoDeleteStop(7 * 24)).assertIsSelected()
                assertEquals(7.days, AppSettings.getOtpAutoDeleteAfter(context))

                composeRule.onNodeWithTag(SettingsTestTags.OTP_AUTO_DELETE_SWITCH).performClick()
                composeRule.onNodeWithTag(SettingsTestTags.OTP_AUTO_DELETE_SWITCH).assertIsOff()
                assertEquals(Duration.ZERO, AppSettings.getOtpAutoDeleteAfter(context))
                composeRule.waitUntil(5_000) {
                    composeRule.onAllNodesWithTag(SettingsTestTags.otpAutoDeleteStop(24)).fetchSemanticsNodes().isEmpty()
                }
            }
            assertEquals(Duration.ZERO, AppSettings.getOtpAutoDeleteAfter(context))
        } finally {
            prefs.edit().remove("otp_auto_delete_after_ms").remove("otp_cleanup_watermark").commit()
        }
    }

    @Test
    fun aSettingsHelpButtonExplainsItWithoutSwitchingIt() {
        context.getSharedPreferences("CleanSmsPrefs", Context.MODE_PRIVATE).edit().remove("group_senders").commit()
        ActivityScenario.launch<SettingsActivity>(SettingsActivity.intent(context, SettingsSection.INBOX)).use {
            val row = composeRule.onNodeWithTag(SettingsTestTags.GROUP_SENDERS)
            row.performScrollTo().assertIsOff()
            composeRule.onNodeWithContentDescription("Help with Group by sender").performClick()
            composeRule.onNodeWithText("Your messages aren't changed", substring = true).assertIsDisplayed()
            composeRule.onNodeWithText("OK").performClick()
            row.assertIsOff()
        }
    }

    @Test
    fun theMainScreenOpensEachSectionAndShowsWhatChangedThere() {
        ActivityScenario.launch(SettingsActivity::class.java).use {
            SettingsSection.entries.forEach { section ->
                composeRule.onNodeWithTag(SettingsTestTags.section(section)).performScrollTo().performClick()
                composeRule.waitUntil(5_000) { composeRule.onAllNodesWithTag(SettingsTestTags.section(section)).fetchSemanticsNodes().isEmpty() }
                composeRule.onNodeWithText(context.getString(section.title)).assertIsDisplayed()
                composeRule.onNodeWithContentDescription("Back").performClick()
                composeRule.waitUntil(5_000) { composeRule.onAllNodesWithTag(SettingsTestTags.section(section)).fetchSemanticsNodes().isNotEmpty() }
            }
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
    fun aboutSectionOpensPrivacyPolicyAndTermsInApp() {
        ActivityScenario.launch(SettingsActivity::class.java).use {
            composeRule.onNodeWithTag(SettingsTestTags.TERMS).performScrollTo().assertIsDisplayed().performClick()
            composeRule.waitUntil(5_000) {
                composeRule.onAllNodesWithTag(LegalTestTags.screen(LegalDocument.TERMS)).fetchSemanticsNodes().isNotEmpty()
            }
            composeRule.onNodeWithTag(LegalTestTags.screen(LegalDocument.TERMS)).assertIsDisplayed()
            composeRule.onNodeWithText(context.getString(R.string.legal_terms_title)).assertIsDisplayed()
            assertTrue(composeRule.onAllNodesWithText(context.getString(R.string.legal_terms_law_heading)).fetchSemanticsNodes().isNotEmpty())
            composeRule.onNodeWithContentDescription("Back").performClick()

            composeRule.waitUntil(5_000) {
                composeRule.onAllNodesWithTag(SettingsTestTags.PRIVACY).fetchSemanticsNodes().isNotEmpty()
            }
            composeRule.onNodeWithTag(SettingsTestTags.PRIVACY).performScrollTo().assertIsDisplayed().performClick()
            composeRule.waitUntil(5_000) {
                composeRule.onAllNodesWithTag(LegalTestTags.screen(LegalDocument.PRIVACY)).fetchSemanticsNodes().isNotEmpty()
            }
            composeRule.onNodeWithTag(LegalTestTags.screen(LegalDocument.PRIVACY)).assertIsDisplayed()
            composeRule.onNodeWithText(context.getString(R.string.legal_privacy_title)).assertIsDisplayed()
            assertTrue(composeRule.onAllNodesWithText(context.getString(R.string.legal_privacy_access_heading)).fetchSemanticsNodes().isNotEmpty())
        }
    }

    @Test
    fun aboutGroupShowsVersionAndWhatsNew() {
        ActivityScenario.launch(SettingsActivity::class.java).use {
            composeRule.onNodeWithTag(SettingsTestTags.VERSION).performScrollTo().assertIsDisplayed()
            composeRule.onNodeWithText(context.getString(R.string.settings_version)).assertIsDisplayed()
            composeRule.onNodeWithText(BuildConfig.VERSION_NAME).assertIsDisplayed()
            composeRule.onNodeWithTag(SettingsTestTags.WHATS_NEW).performScrollTo().assertIsDisplayed()
            composeRule.onNodeWithText(context.getString(R.string.whats_new)).assertIsDisplayed()
        }
    }

    @Test
    fun legalScreensShowTheirDocumentText() {
        LegalDocument.entries.forEach { document ->
            ActivityScenario.launch<LegalActivity>(LegalActivity.intent(context, document)).use {
                composeRule.waitUntil(5_000) {
                    composeRule.onAllNodesWithTag(LegalTestTags.screen(document)).fetchSemanticsNodes().isNotEmpty()
                }
                composeRule.onNodeWithTag(LegalTestTags.screen(document)).assertIsDisplayed()
                composeRule.onNodeWithText(context.getString(document.title)).assertIsDisplayed()
                assertTrue(composeRule.onAllNodesWithText(context.getString(R.string.legal_effective_date)).fetchSemanticsNodes().isNotEmpty())
                composeRule.onNodeWithContentDescription("Back").assertIsDisplayed()
            }
            composeRule.waitUntil(5_000) {
                composeRule.onAllNodesWithTag(LegalTestTags.screen(document)).fetchSemanticsNodes().isEmpty()
            }
        }
    }
}
