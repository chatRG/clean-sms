package com.praveenpuglia.cleansms

import com.praveenpuglia.cleansms.ui.thread.createMessageListItems
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.Locale

class ThreadMessageGroupingTest {
    @Test
    fun todaySkipsDayLabelWhileYesterdayKeepsIt() {
        val now = Calendar.getInstance().apply {
            set(2026, Calendar.AUGUST, 8, 12, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val yesterday = now.clone() as Calendar
        yesterday.add(Calendar.DAY_OF_YEAR, -1)

        val todayItems = createMessageListItems(listOf(message(1, now.timeInMillis)), now.timeInMillis)
        val yesterdayItems = createMessageListItems(listOf(message(2, yesterday.timeInMillis)), now.timeInMillis)

        assertEquals(listOf(MessageListItem.MessageItem(message(1, now.timeInMillis))), todayItems)
        assertTrue(yesterdayItems.first() is MessageListItem.DayIndicator)
        assertEquals("Yesterday", (yesterdayItems.first() as MessageListItem.DayIndicator).label)
    }

    @Test
    fun groupsConsecutiveMessagesUnderOneDayIndicator() {
        val now = date(2026, Calendar.AUGUST, 20)
        val firstDay = date(2026, Calendar.AUGUST, 11)
        val secondDay = date(2026, Calendar.AUGUST, 12)
        val messages = listOf(message(1, firstDay), message(2, firstDay + 60_000), message(3, secondDay))

        val items = createMessageListItems(messages, now, locale = Locale.US)

        assertEquals(5, items.size)
        assertEquals("11 Aug 2026", (items[0] as MessageListItem.DayIndicator).label)
        assertEquals(listOf(1L, 2L, 3L), items.filterIsInstance<MessageListItem.MessageItem>().map { it.message.id })
        assertEquals("12 Aug 2026", (items[3] as MessageListItem.DayIndicator).label)
    }

    @Test
    fun threadSpanningYesterdayAndTodayShowsBothDayLabels() {
        val now = date(2026, Calendar.AUGUST, 8)
        val yesterday = date(2026, Calendar.AUGUST, 7)
        val today = date(2026, Calendar.AUGUST, 8)
        val messages = listOf(message(1, yesterday), message(2, today))

        val items = createMessageListItems(messages, now, locale = Locale.US)

        assertEquals(4, items.size)
        assertEquals("Yesterday", (items[0] as MessageListItem.DayIndicator).label)
        assertTrue(items[1] is MessageListItem.MessageItem)
        assertEquals("Today", (items[2] as MessageListItem.DayIndicator).label)
        assertTrue(items[3] is MessageListItem.MessageItem)
    }

    @Test
    fun todayOnlyThreadHasNoDayLabel() {
        val now = date(2026, Calendar.AUGUST, 8)
        val today = date(2026, Calendar.AUGUST, 8)
        val items = createMessageListItems(listOf(message(1, today), message(2, today + 60_000)), now, locale = Locale.US)

        assertEquals(2, items.size)
        assertTrue(items.all { it is MessageListItem.MessageItem })
    }

    @Test
    fun emptyConversationHasNoListItems() {
        assertTrue(createMessageListItems(emptyList()).isEmpty())
    }

    private fun date(year: Int, month: Int, day: Int) = Calendar.getInstance().apply {
        set(year, month, day, 12, 0, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    private fun message(id: Long, date: Long) = Message(id, 1, "sender", "body", date, 1)
}
