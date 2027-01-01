package com.praveenpuglia.cleansms.reminders

import java.time.DateTimeException
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.roundToLong

enum class ReminderKind { PAYMENT, DELIVERY, EVENT, EXPIRY }

/** One important date read from a message. [dueAt] is the start of the local day it falls on. */
data class ParsedReminder(
    val kind: ReminderKind,
    val dueAt: Long,
    val detail: String,
    val amountPaise: Long?,
)

/**
 * Finds the important date in an SMS: a bill or EMI due date, a delivery window, an expiry/renewal or a
 * booking/appointment. Deliberately conservative: an SMS only produces a reminder when a date sits next
 * to a matching keyword (payment, delivery, expiry, appointment …), so OTPs and everyday chat stay quiet.
 */
object ReminderParser {
    private const val WINDOW = 70
    private const val MAX_PER_MESSAGE = 2
    private const val MAX_PAST_DAYS = 45L
    private const val MAX_FUTURE_DAYS = 270L

    private const val MONTH = "(?:jan(?:uary)?|feb(?:ruary)?|mar(?:ch)?|apr(?:il)?|may|jun(?:e)?|jul(?:y)?|aug(?:ust)?|sep(?:t|tember)?|oct(?:ober)?|nov(?:ember)?|dec(?:ember)?)"
    private const val DAY = "([0-3]?\\d)(?:st|nd|rd|th)?"
    private const val YEAR = "(\\d{4}|\\d{2})"

    private val monthNames = mapOf(
        "jan" to 1, "january" to 1, "feb" to 2, "february" to 2, "mar" to 3, "march" to 3,
        "apr" to 4, "april" to 4, "may" to 5, "jun" to 6, "june" to 6, "jul" to 7, "july" to 7,
        "aug" to 8, "august" to 8, "sep" to 9, "sept" to 9, "september" to 9,
        "oct" to 10, "october" to 10, "nov" to 11, "november" to 11, "dec" to 12, "december" to 12,
    )

    private val dayMonthYear = Regex("$DAY[\\s\\-/.,]+$MONTH(?:[\\s\\-/.,]+$YEAR)?\\b", RegexOption.IGNORE_CASE)
    private val monthDayYear = Regex("\\b$MONTH[\\s\\-/.,]+$DAY(?:[\\s\\-/.,]+$YEAR)?\\b", RegexOption.IGNORE_CASE)
    private val numericDate = Regex("\\b(\\d{1,2})[/\\-.](\\d{1,2})(?:[/\\-.](\\d{2,4}))?\\b")
    private val relativeDate = Regex("\\b(today|tonight|tomorrow|tmrw|day\\s+after\\s+tomorrow)\\b", RegexOption.IGNORE_CASE)
    private val currency = Regex("(?:₹|rs\\.?|inr)\\s*([0-9][0-9,]*(?:\\.\\d{1,2})?)", RegexOption.IGNORE_CASE)

    private val deliveryWords = listOf("deliver", "arriv", "shipment", "shipped", "dispatch", "courier", "parcel", "package")
    private val paymentWords = listOf(
        "due date", "payment due", "minimum due", "total due", "amount due", "due amount", "due on", "due by",
        "due before", "pay by", "pay before", "pay on", "please pay", "last date", "bill due", "bill is due",
        "emi", "instalment", "installment", "premium", "outstanding", "recharge", "to be paid", "due today",
        "due tomorrow",
    )
    private val expiryWords = listOf(
        "expire", "expiry", "expiring", "valid till", "valid until", "valid upto", "valid up to", "validity",
        "renewal", "renew by", "renew before",
    )
    private val eventWords = listOf(
        "appointment", "booking", "reservation", "check-in", "check in", "scheduled", "visit", "consultation",
        "meeting", "webinar", "class", "session", "flight", "train", "bus", "ticket", "journey", "departure", "event",
    )
    private val dueWord = Regex("\\bdue\\b")
    private val outForDelivery = Regex("\\bout for delivery\\b", RegexOption.IGNORE_CASE)

    private class DateHit(val start: Int, val end: Int, val date: LocalDate?)

    /**
     * Parses [body], dated [messageAt], against [now]; all day boundaries use [zone].
     * Returns the reminders worth surfacing (0, 1 or 2), newest intent first, deduplicated by kind and day.
     */
    fun parse(body: String, messageAt: Long, now: Long = System.currentTimeMillis(), zone: ZoneId = ZoneId.systemDefault()): List<ParsedReminder> {
        if (body.isBlank()) return emptyList()
        val messageDate = Instant.ofEpochMilli(messageAt).atZone(zone).toLocalDate()
        val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        val minDate = today.minusDays(MAX_PAST_DAYS)
        val maxDate = today.plusDays(MAX_FUTURE_DAYS)
        val lower = body.lowercase()

        val hits = mutableListOf<DateHit>()
        fun addHits(regex: Regex, toDate: (MatchResult) -> LocalDate?) {
            for (m in regex.findAll(body)) {
                hits += DateHit(m.range.first, m.range.last + 1, toDate(m))
            }
        }
        addHits(dayMonthYear) { m ->
            val day = m.groupValues[1].toIntOrNull() ?: return@addHits null
            val month = monthNames[m.groupValues[2].lowercase()] ?: return@addHits null
            val year = parseYear(m.groupValues[3])
            resolveDate(year, month, day, messageDate)
        }
        addHits(monthDayYear) { m ->
            val month = monthNames[m.groupValues[1].lowercase()] ?: return@addHits null
            val day = m.groupValues[2].toIntOrNull() ?: return@addHits null
            val year = parseYear(m.groupValues[3])
            resolveDate(year, month, day, messageDate)
        }
        addHits(numericDate) { m ->
            var first = m.groupValues[1].toIntOrNull() ?: return@addHits null
            var second = m.groupValues[2].toIntOrNull() ?: return@addHits null
            if (first > 31 || second > 31 || first <= 0 || second <= 0) return@addHits null
            // dd/MM until the second field can't be a month, then MM/dd
            if (second > 12 && first <= 12) { val t = first; first = second; second = t }
            if (second > 12) return@addHits null
            val year = parseYear(m.groupValues[3])
            resolveDate(year, second, first, messageDate)
        }
        addHits(relativeDate) { m ->
            val word = m.groupValues[1].lowercase().replace(Regex("\\s+"), " ")
            when {
                word == "today" || word == "tonight" -> messageDate
                word == "tomorrow" || word == "tmrw" -> messageDate.plusDays(1)
                word.startsWith("day after") -> messageDate.plusDays(2)
                else -> null
            }
        }

        // Longest match wins where patterns overlap ("31-Jan-27" shouldn't also be read as "31-Jan")
        val ordered = hits.filter { it.date != null }.sortedWith(compareBy({ it.start }, { -(it.end - it.start) }))
        val disjoint = mutableListOf<DateHit>()
        for (hit in ordered) {
            if (disjoint.none { hit.start < it.end && it.start < hit.end }) disjoint += hit
        }

        val reminders = mutableListOf<ParsedReminder>()
        for (hit in disjoint) {
            val date = hit.date ?: continue
            if (date < minDate || date > maxDate) continue
            val before = lower.substring(maxOf(0, hit.start - WINDOW), hit.start)
            val after = lower.substring(minOf(lower.length, hit.end), minOf(lower.length, hit.end + WINDOW))
            val around = "$before $after"
            val kind = kindOf(around) ?: continue
            val detail = detailOf(kind, around)
            val amount = if (kind == ReminderKind.PAYMENT || kind == ReminderKind.DELIVERY) amountNear(body, lower, hit) else null
            reminders += ParsedReminder(kind, startOfDay(date, zone), detail, amount)
        }
        if (reminders.isEmpty() && outForDelivery.containsMatchIn(body)) {
            reminders += ParsedReminder(ReminderKind.DELIVERY, startOfDay(messageDate, zone), "Out for delivery", null)
        }
        return reminders.distinctBy { it.kind to it.dueAt }.take(MAX_PER_MESSAGE)
    }

    private fun parseYear(raw: String): Int? = when {
        raw.isEmpty() -> null
        raw.length == 4 -> raw.toIntOrNull()
        raw.length == 2 -> raw.toIntOrNull()?.let { if (it < 70) 2000 + it else 1900 + it }
        else -> null
    }

    private fun resolveDate(year: Int?, month: Int, day: Int, messageDate: LocalDate): LocalDate? {
        if (month !in 1..12 || day !in 1..31) return null
        return try {
            if (year != null) {
                LocalDate.of(year, month, day)
            } else {
                // No year in the text: the closest year that isn't already well past when the SMS arrived
                var candidate = LocalDate.of(messageDate.year, month, day)
                if (candidate.isBefore(messageDate.minusDays(60))) candidate = candidate.plusYears(1)
                candidate
            }
        } catch (e: DateTimeException) {
            null
        }
    }

    private fun kindOf(around: String): ReminderKind? = when {
        deliveryWords.any { it in around } -> ReminderKind.DELIVERY
        paymentWords.any { it in around } || dueWord.containsMatchIn(around) -> ReminderKind.PAYMENT
        expiryWords.any { it in around } -> ReminderKind.EXPIRY
        eventWords.any { it in around } -> ReminderKind.EVENT
        else -> null
    }

    private fun detailOf(kind: ReminderKind, around: String): String = when (kind) {
        ReminderKind.PAYMENT -> "Payment due"
        ReminderKind.DELIVERY -> if ("out for delivery" in around) "Out for delivery" else "Delivery expected"
        ReminderKind.EXPIRY -> "Expires"
        ReminderKind.EVENT -> when {
            "appointment" in around -> "Appointment"
            "booking" in around || "reservation" in around -> "Booking"
            "check-in" in around || "check in" in around -> "Check-in"
            "flight" in around -> "Flight"
            "train" in around -> "Train"
            "bus" in around -> "Bus"
            "class" in around || "session" in around || "webinar" in around -> "Class"
            "meeting" in around -> "Meeting"
            else -> "Upcoming event"
        }
    }

    /** The rupee amount the message is about: skips minimum-due and fee/cashback noise, prefers the total. */
    private fun amountNear(body: String, lower: String, hit: DateHit): Long? {
        val candidates = currency.findAll(body).filter { m ->
            val before = lower.substring(maxOf(0, m.range.first - 28), m.range.first)
            listOf("minimum", "min due", "min. due", "late fee", "penalty", "cashback", "reward", "discount", "save").none { it in before }
        }.mapNotNull { m ->
            val value = m.groupValues[1].replace(",", "").toDoubleOrNull() ?: return@mapNotNull null
            val paise = (value * 100).roundToLong()
            if (paise <= 0) null else Triple(m.range.first, m.range.last + 1, paise)
        }.toList()
        if (candidates.isEmpty()) return null
        val totalPhrase = Regex("total\\s+(?:amount\\s+)?due|amount\\s+due|total\\s+outstanding").find(lower)?.range
        if (totalPhrase != null) {
            val total = candidates.firstOrNull { it.first in totalPhrase.last..(totalPhrase.last + 40) }
            if (total != null) return total.third
        }
        val mid = (hit.start + hit.end) / 2
        return candidates.minByOrNull { minOf(kotlin.math.abs(it.first - mid), kotlin.math.abs(it.second - mid)) }?.third
    }

    fun startOfDay(date: LocalDate, zone: ZoneId): Long = date.atStartOfDay(zone).toInstant().toEpochMilli()
}
