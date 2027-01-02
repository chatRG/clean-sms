package com.cleanersms.ui.reminders

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class ReminderAnchorTest {
    private val today = LocalDate.of(2027, 1, 10)

    @Test
    fun opensAtTodayWhenPastAndFutureGroupsExist() {
        val dates = listOf(today.minusDays(12), today.minusDays(1), today, today.plusDays(3))
        assertEquals(2, reminderAnchorIndex(dates, today))
    }

    @Test
    fun opensAtFirstUpcomingGroupWhenTodayIsEmpty() {
        val dates = listOf(today.minusDays(4), today.plusDays(2), today.plusDays(9))
        assertEquals(1, reminderAnchorIndex(dates, today))
    }

    @Test
    fun fallsBackToMostRecentGroupWhenEverythingIsPast() {
        val dates = listOf(today.minusDays(20), today.minusDays(6), today.minusDays(2))
        assertEquals(2, reminderAnchorIndex(dates, today))
    }

    @Test
    fun emptyListReturnsZeroWithoutCrashing() {
        assertEquals(0, reminderAnchorIndex(emptyList(), today))
    }
}
