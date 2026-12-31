package com.praveenpuglia.cleansms.ui

import android.content.Context
import android.text.format.DateFormat
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import java.text.SimpleDateFormat
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * The app's one clock/day formatter. It honours the user's 12/24-hour setting and the device
 * locale everywhere (inbox rows, conversation metadata, day separators, highlights, stats), so no
 * screen carries its own hardcoded pattern or English month/weekday tables.
 *
 * The functions are pure for unit tests; Compose screens read [rememberIs24Hour] and [rememberLocale].
 */
object DateFormats {
    fun is24Hour(context: Context): Boolean = DateFormat.is24HourFormat(context)

    /** Clock time: "9:05 AM" or "21:05", per the 12/24-hour setting and locale. */
    fun time(
        millis: Long,
        is24Hour: Boolean,
        locale: Locale = Locale.getDefault(),
        zone: ZoneId = ZoneId.systemDefault(),
    ): String {
        val pattern = if (is24Hour) "HH:mm" else "h:mm a"
        return SimpleDateFormat(pattern, locale).apply {
            timeZone = TimeZone.getTimeZone(zone)
        }.format(Date(millis))
    }

    fun sameDay(first: Long, second: Long, zone: ZoneId = ZoneId.systemDefault()): Boolean =
        localDate(first, zone) == localDate(second, zone)

    fun dayKey(millis: Long, zone: ZoneId = ZoneId.systemDefault()): String =
        localDate(millis, zone).toString()

    /** Short weekday name for a row, e.g. "Sun" (locale-aware). */
    fun shortWeekday(millis: Long, locale: Locale = Locale.getDefault(), zone: ZoneId = ZoneId.systemDefault()): String =
        localDate(millis, zone).dayOfWeek.getDisplayName(TextStyle.SHORT, locale)

    /** Full weekday name for a day separator, e.g. "Sunday" (locale-aware). */
    fun weekday(millis: Long, locale: Locale = Locale.getDefault(), zone: ZoneId = ZoneId.systemDefault()): String =
        localDate(millis, zone).dayOfWeek.getDisplayName(TextStyle.FULL, locale)

    /** Day and short month, e.g. "30 Jul" (locale-aware). */
    fun shortDate(millis: Long, locale: Locale = Locale.getDefault(), zone: ZoneId = ZoneId.systemDefault()): String =
        DateTimeFormatter.ofPattern("d MMM", locale).format(localDate(millis, zone))

    /** Day, short month and year, e.g. "11 Aug 2026" (locale-aware, no English ordinal suffix). */
    fun dayDate(millis: Long, locale: Locale = Locale.getDefault(), zone: ZoneId = ZoneId.systemDefault()): String =
        DateTimeFormatter.ofPattern("d MMM yyyy", locale).format(localDate(millis, zone))

    /** Day of month numeral, e.g. "11", for stats labels. */
    fun dayOfMonth(millis: Long, zone: ZoneId = ZoneId.systemDefault()): String =
        localDate(millis, zone).dayOfMonth.toString()

    /**
     * Row timestamp: time for today, "Yesterday, 9:05 AM", "Sun, 9:05 AM" within the last week,
     * else "30 Jul, 9:05 AM".
     */
    fun inboxDate(
        timestamp: Long,
        nowMillis: Long = System.currentTimeMillis(),
        is24Hour: Boolean = false,
        locale: Locale = Locale.getDefault(),
        zone: ZoneId = ZoneId.systemDefault(),
        yesterdayLabel: String = "Yesterday",
    ): String {
        val clock = time(timestamp, is24Hour, locale, zone)
        val date = localDate(timestamp, zone)
        val today = localDate(nowMillis, zone)
        if (date == today) return clock
        val daysAgo = ChronoUnit.DAYS.between(date, today)
        if (daysAgo == 1L) return "$yesterdayLabel, $clock"
        if (daysAgo in 2..6) return "${shortWeekday(timestamp, locale, zone)}, $clock"
        return "${shortDate(timestamp, locale, zone)}, $clock"
    }

    /** Time inside a conversation: clock time for today, else "30 Jul, 9:05 AM". */
    fun messageTime(
        timestamp: Long,
        nowMillis: Long = System.currentTimeMillis(),
        is24Hour: Boolean = false,
        locale: Locale = Locale.getDefault(),
        zone: ZoneId = ZoneId.systemDefault(),
    ): String {
        val clock = time(timestamp, is24Hour, locale, zone)
        return if (sameDay(timestamp, nowMillis, zone)) clock else "${shortDate(timestamp, locale, zone)}, $clock"
    }

    /** Day separator label: "Today", "Yesterday", the weekday within the last week, else "11 Aug 2026". */
    fun dayLabel(
        timestamp: Long,
        nowMillis: Long = System.currentTimeMillis(),
        locale: Locale = Locale.getDefault(),
        zone: ZoneId = ZoneId.systemDefault(),
        todayLabel: String = "Today",
        yesterdayLabel: String = "Yesterday",
    ): String = when (val daysAgo = ChronoUnit.DAYS.between(localDate(timestamp, zone), localDate(nowMillis, zone))) {
        0L -> todayLabel
        1L -> yesterdayLabel
        in 2..6 -> weekday(timestamp, locale, zone)
        else -> dayDate(timestamp, locale, zone)
    }

    private fun localDate(millis: Long, zone: ZoneId): LocalDate =
        Instant.ofEpochMilli(millis).atZone(zone).toLocalDate()
}

/** The device's 24-hour setting, read once per composition. */
@Composable
fun rememberIs24Hour(): Boolean {
    val context = LocalContext.current
    return remember(context) { DateFormats.is24Hour(context) }
}

/** The device's locale, read once per composition. */
@Composable
fun rememberLocale(): Locale = LocalConfiguration.current.locales[0]
