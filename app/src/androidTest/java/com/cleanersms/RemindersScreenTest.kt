package com.cleanersms

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.unit.dp
import com.cleanersms.reminders.Reminder
import com.cleanersms.reminders.ReminderKind
import com.cleanersms.ui.reminders.RemindersScreen
import com.cleanersms.ui.reminders.RemindersTestTags
import com.cleanersms.ui.theme.CleanSmsTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class RemindersScreenTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val zone: ZoneId = ZoneId.systemDefault()

    private fun due(daysFromNow: Long): Long =
        LocalDate.now(zone).plusDays(daysFromNow).atStartOfDay(zone).toInstant().toEpochMilli()

    private fun reminder(
        id: String,
        kind: ReminderKind,
        days: Long,
        amount: Long? = null,
        title: String = "HDFC Bank",
    ) = Reminder(
        id = id,
        kind = kind,
        dueAt = due(days),
        title = title,
        detail = if (kind == ReminderKind.PAYMENT) "Payment due" else "Delivery expected",
        amountPaise = amount,
        messageId = 1,
        threadId = 1,
        address = "VM-HDFCBK-S",
        messageAt = System.currentTimeMillis(),
    )

    @Test
    fun upcomingShowsTimelineAndCardActions() {
        val items = listOf(
            reminder("pay", ReminderKind.PAYMENT, 0, 1479900),
            reminder("ship", ReminderKind.DELIVERY, 1, title = "Flipkart"),
        )
        var toggled: Reminder? = null
        var opened: Reminder? = null

        composeRule.setContent {
            CleanSmsTheme {
                RemindersScreen(
                    reminders = items,
                    doneIds = emptySet(),
                    loadFailed = false,
                    onToggleDone = { toggled = it },
                    onOpenReminder = { opened = it },
                )
            }
        }

        composeRule.onNodeWithText("Reminders").assertIsDisplayed()
        composeRule.onAllNodesWithText("₹14,799", substring = true).onFirst().assertIsDisplayed()
        composeRule.onNodeWithTag(RemindersTestTags.day(LocalDate.now(zone))).performClick()
        composeRule.onNodeWithText("Mark as done").assertDoesNotExist()
        composeRule.onNodeWithText("Open").assertDoesNotExist()
        composeRule.onAllNodesWithContentDescription("Mark as done").onFirst().assertIsDisplayed()
        composeRule.onNodeWithTag(RemindersTestTags.markDone("pay"))
            .assertIsDisplayed()
            .assertWidthIsEqualTo(48.dp)
            .assertHeightIsEqualTo(48.dp)
            .performClick()
        composeRule.runOnIdle { assertEquals("pay", toggled?.id) }
        composeRule.onNodeWithText("HDFC Bank").performClick()
        composeRule.runOnIdle { assertEquals("pay", opened?.id) }
    }

    @Test
    fun emptyRemindersShowEmptyState() {
        composeRule.setContent {
            CleanSmsTheme {
                RemindersScreen(
                    reminders = emptyList(),
                    doneIds = emptySet(),
                    loadFailed = false,
                    onToggleDone = {},
                    onOpenReminder = {},
                )
            }
        }
        composeRule.onNodeWithText("No reminders yet").assertIsDisplayed()
    }

    @Test
    fun timelineOpensAtTodayWhenPastRemindersExist() {
        val pastDate = LocalDate.now(zone).minusDays(10)
        val items = listOf(
            reminder("past", ReminderKind.PAYMENT, -10, title = "Old bill"),
            reminder("pay", ReminderKind.PAYMENT, 0, 1479900),
            reminder("ship", ReminderKind.DELIVERY, 2, title = "Flipkart"),
        )
        composeRule.setContent {
            CleanSmsTheme {
                RemindersScreen(
                    reminders = items,
                    doneIds = emptySet(),
                    loadFailed = false,
                    onToggleDone = {},
                    onOpenReminder = {},
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag(RemindersTestTags.group(LocalDate.now(zone))).assertIsDisplayed()
        composeRule.onNodeWithTag(RemindersTestTags.group(pastDate)).assertDoesNotExist()
        composeRule.onNodeWithTag(RemindersTestTags.day(LocalDate.now(zone))).assertIsSelected()
    }

    @Test
    fun timelineOpensAtMostRecentGroupWhenAllRemindersArePast() {
        val recentPast = LocalDate.now(zone).minusDays(2)
        val olderPast = LocalDate.now(zone).minusDays(12)
        val items = listOf(
            reminder("older", ReminderKind.PAYMENT, -12, title = "Older bill"),
            reminder("recent", ReminderKind.PAYMENT, -2, title = "Recent bill"),
        )
        composeRule.setContent {
            CleanSmsTheme {
                RemindersScreen(
                    reminders = items,
                    doneIds = emptySet(),
                    loadFailed = false,
                    onToggleDone = {},
                    onOpenReminder = {},
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag(RemindersTestTags.group(recentPast)).assertIsDisplayed()
        composeRule.onNodeWithTag(RemindersTestTags.group(olderPast)).assertDoesNotExist()
    }

    @Test
    fun timelineAnchorsAtTodayAfterRemindersLoad() {
        val items = listOf(
            reminder("past", ReminderKind.PAYMENT, -8, title = "Old bill"),
            reminder("pay", ReminderKind.PAYMENT, 0, 1479900),
        )
        var reminders by mutableStateOf<List<Reminder>?>(null)
        composeRule.setContent {
            CleanSmsTheme {
                RemindersScreen(
                    reminders = reminders,
                    doneIds = emptySet(),
                    loadFailed = false,
                    onToggleDone = {},
                    onOpenReminder = {},
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.runOnIdle { reminders = items }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag(RemindersTestTags.group(LocalDate.now(zone))).assertIsDisplayed()
        composeRule.onNodeWithTag(RemindersTestTags.group(LocalDate.now(zone).minusDays(8))).assertDoesNotExist()
    }

    @Test
    fun doneReminderShowsRestoreActionInline() {
        val items = listOf(reminder("pay", ReminderKind.PAYMENT, 0, 1479900))
        var toggled: Reminder? = null
        composeRule.setContent {
            CleanSmsTheme {
                RemindersScreen(
                    reminders = items,
                    doneIds = setOf("pay"),
                    loadFailed = false,
                    onToggleDone = { toggled = it },
                    onOpenReminder = {},
                )
            }
        }
        composeRule.onNodeWithTag(RemindersTestTags.restore("pay"))
            .assertIsDisplayed()
            .assertWidthIsEqualTo(48.dp)
            .assertHeightIsEqualTo(48.dp)
            .performClick()
        composeRule.onNodeWithText("Restore").assertDoesNotExist()
        composeRule.onNodeWithContentDescription("Restore").assertIsDisplayed()
        composeRule.onNodeWithText("Mark as done").assertDoesNotExist()
        composeRule.onNodeWithContentDescription("Mark as done").assertDoesNotExist()
        composeRule.onNodeWithTag(RemindersTestTags.markDone("pay")).assertDoesNotExist()
        composeRule.runOnIdle { assertEquals("pay", toggled?.id) }
    }
}
