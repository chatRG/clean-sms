package com.praveenpuglia.cleansms

import com.praveenpuglia.cleansms.reminders.ReminderKind
import com.praveenpuglia.cleansms.reminders.ReminderParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

class ReminderParserTest {
    private val zone = ZoneId.of("Asia/Kolkata")
    private val now = at(2027, 1, 1)

    private fun at(year: Int, month: Int, day: Int): Long =
        LocalDate.of(year, month, day).atTime(LocalTime.of(10, 0)).atZone(zone).toInstant().toEpochMilli()

    private fun due(year: Int, month: Int, day: Int): Long =
        LocalDate.of(year, month, day).atStartOfDay(zone).toInstant().toEpochMilli()

    @Test
    fun billDueDateWithAmount() {
        val body = "Dear Customer, Your electricity bill of Rs. 2,340.00 is due on 14-Jan-2027. Please pay before the due date to avoid late fee."
        val result = ReminderParser.parse(body, now, now, zone)
        assertEquals(1, result.size)
        val reminder = result.single()
        assertEquals(ReminderKind.PAYMENT, reminder.kind)
        assertEquals(due(2027, 1, 14), reminder.dueAt)
        assertEquals(234000L, reminder.amountPaise)
        assertEquals("Payment due", reminder.detail)
    }

    @Test
    fun creditCardTotalDueBeatsMinimumDue() {
        val body = "HDFC Bank Credit Card: Total Amount Due Rs 14,799.00. Minimum Due Rs 740. Due Date: 31/01/2027. Pay now to avoid charges."
        val reminder = ReminderParser.parse(body, now, now, zone).single()
        assertEquals(ReminderKind.PAYMENT, reminder.kind)
        assertEquals(due(2027, 1, 31), reminder.dueAt)
        assertEquals(1479900L, reminder.amountPaise)
    }

    @Test
    fun deliveryDateInLongForm() {
        val body = "Your order has been shipped and will arrive on 3 Jan 2027. Track it in the app."
        val reminder = ReminderParser.parse(body, now, now, zone).single()
        assertEquals(ReminderKind.DELIVERY, reminder.kind)
        assertEquals(due(2027, 1, 3), reminder.dueAt)
        assertEquals("Delivery expected", reminder.detail)
    }

    @Test
    fun relativeTomorrowIsAnchoredToTheMessageDay() {
        // Message arrived on 30 Dec saying "tomorrow": the date is 31 Dec, not "tomorrow from today"
        val messageAt = at(2026, 12, 30)
        val reminder = ReminderParser.parse("Your package is arriving tomorrow.", messageAt, now, zone).single()
        assertEquals(ReminderKind.DELIVERY, reminder.kind)
        assertEquals(due(2026, 12, 31), reminder.dueAt)
    }

    @Test
    fun outForDeliveryWithoutDate() {
        val body = "Out for delivery: your parcel will reach you soon."
        val reminder = ReminderParser.parse(body, now, now, zone).single()
        assertEquals(ReminderKind.DELIVERY, reminder.kind)
        assertEquals(due(2027, 1, 1), reminder.dueAt)
        assertEquals("Out for delivery", reminder.detail)
    }

    @Test
    fun appointmentIsAnEvent() {
        val body = "Appointment confirmed at City Clinic on 05-Feb-2027 at 11:30 AM."
        val reminder = ReminderParser.parse(body, now, now, zone).single()
        assertEquals(ReminderKind.EVENT, reminder.kind)
        assertEquals(due(2027, 2, 5), reminder.dueAt)
        assertEquals("Appointment", reminder.detail)
    }

    @Test
    fun validityExpiry() {
        val body = "Your data card validity expires on 20 Jan 2027. Recharge now to keep browsing."
        val reminder = ReminderParser.parse(body, now, now, zone).single()
        assertEquals(ReminderKind.EXPIRY, reminder.kind)
        assertEquals(due(2027, 1, 20), reminder.dueAt)
        assertEquals("Expires", reminder.detail)
    }

    @Test
    fun yearRollsForwardWhenTheMessageOmitsIt() {
        val messageAt = at(2026, 12, 28)
        val reminder = ReminderParser.parse("Your bill is due on 2 Jan. Pay to avoid late fee.", messageAt, now, zone).single()
        assertEquals(due(2027, 1, 2), reminder.dueAt)
    }

    @Test
    fun otpAndChatProduceNoReminder() {
        assertTrue(ReminderParser.parse("482913 is your OTP for SBI NetBanking. Valid for 10 minutes. Do not share it with anyone.", now, now, zone).isEmpty())
        assertTrue(ReminderParser.parse("Let's meet at the cafe at 2pm, see you there!", now, now, zone).isEmpty())
        assertTrue(ReminderParser.parse("Your OTP expires in 10 minutes.", now, now, zone).isEmpty())
    }

    @Test
    fun stalePastDueDatesAreSkipped() {
        val old = at(2026, 1, 2)
        val body = "Your bill of Rs 499 is due on 05-Jan-2026."
        assertTrue(ReminderParser.parse(body, old, now, zone).isEmpty())
    }

    @Test
    fun amountOnlyKeptWhenPresent() {
        val noAmount = ReminderParser.parse("Payment due on 10 Feb 2027 for your broadband bill.", now, now, zone).single()
        assertNull(noAmount.amountPaise)
        assertEquals(ReminderKind.PAYMENT, noAmount.kind)
        assertEquals(due(2027, 2, 10), noAmount.dueAt)
    }
}
