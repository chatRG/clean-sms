package com.praveenpuglia.cleansms

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.junit4.v2.createComposeRule
import com.praveenpuglia.cleansms.reminders.Reminder
import com.praveenpuglia.cleansms.reminders.ReminderKind
import com.praveenpuglia.cleansms.ui.reminders.RemindersScreen
import com.praveenpuglia.cleansms.ui.reminders.RemindersTestTags
import com.praveenpuglia.cleansms.ui.theme.CleanSmsTheme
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
        composeRule.onNodeWithText("Upcoming").assertIsDisplayed()
        composeRule.onNodeWithText("₹14,799", substring = true).assertIsDisplayed()
        composeRule.onNodeWithTag(RemindersTestTags.day(LocalDate.now(zone))).performClick()
        composeRule.onAllNodesWithText("Mark as done").onFirst().performClick()
        composeRule.runOnIdle { assertEquals("pay", toggled?.id) }
        composeRule.onAllNodesWithText("Open").onFirst().performClick()
        composeRule.runOnIdle { assertEquals("pay", opened?.id) }
    }

    @Test
    fun emptyUpcomingAndDoneHaveEmptyStates() {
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
        composeRule.onNodeWithTag(RemindersTestTags.TAB_DONE).performClick()
        composeRule.onNodeWithText("Nothing done yet").assertIsDisplayed()
    }

    @Test
    fun doneTabShowsRestoreAction() {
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
        composeRule.onNodeWithTag(RemindersTestTags.TAB_DONE).performClick()
        composeRule.onNodeWithText("Restore").performClick()
        composeRule.runOnIdle { assertEquals("pay", toggled?.id) }
    }
}
