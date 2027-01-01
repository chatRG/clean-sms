package com.praveenpuglia.cleansms.ui.reminders

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.praveenpuglia.cleansms.R
import com.praveenpuglia.cleansms.reminders.Reminder
import com.praveenpuglia.cleansms.reminders.ReminderKind
import com.praveenpuglia.cleansms.ui.EmptyState
import com.praveenpuglia.cleansms.ui.rememberLocale
import com.praveenpuglia.cleansms.ui.rowClickable
import com.praveenpuglia.cleansms.ui.theme.Spacing
import com.praveenpuglia.cleansms.ui.theme.tabular
import java.text.NumberFormat
import java.time.Instant
import java.time.LocalDate
import java.time.Month
import java.time.ZoneId
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import java.util.Locale

/** Test anchors for the Reminders screen. */
object RemindersTestTags {
    const val TABS = "reminders_tabs"
    const val TAB_UPCOMING = "reminders_tab_upcoming"
    const val TAB_DONE = "reminders_tab_done"
    const val DATE_STRIP = "reminders_date_strip"
    const val LIST = "reminders_list"
    fun day(date: LocalDate) = "reminders_day_$date"
}

private enum class ReminderTab { UPCOMING, DONE }

private sealed interface StripEntry {
    data class MonthMark(val month: Month) : StripEntry
    data class DayEntry(val date: LocalDate) : StripEntry
}

private val rupees: NumberFormat = NumberFormat.getCurrencyInstance(Locale.forLanguageTag("en-IN"))

/** "₹14,799" or "₹486.50" (Indian grouping; paise only when there are some). */
private fun formatRupees(paise: Long): String = synchronized(rupees) {
    val fraction = if (paise % 100 == 0L) 0 else 2
    rupees.minimumFractionDigits = fraction
    rupees.maximumFractionDigits = fraction
    rupees.format(paise / 100.0)
}

/**
 * Reminders tab: important dates found in messages, with a date strip over a timeline grouped by day.
 * Upcoming reminders can be marked done (kept on this phone) and opened back in their conversation.
 */
@Composable
fun RemindersScreen(
    reminders: List<Reminder>?,
    doneIds: Set<String>,
    loadFailed: Boolean,
    onToggleDone: (Reminder) -> Unit,
    onOpenReminder: (Reminder) -> Unit,
    modifier: Modifier = Modifier,
) {
    val locale = rememberLocale()
    val zone = remember { ZoneId.systemDefault() }
    val today = remember { LocalDate.now(zone) }
    var tabName by rememberSaveable { mutableStateOf(ReminderTab.UPCOMING.name) }
    val selectedTab = ReminderTab.valueOf(tabName)
    var selectedDateIso by rememberSaveable { mutableStateOf(today.toString()) }
    val selectedDate = LocalDate.parse(selectedDateIso)
    var scrollRequest by remember { mutableIntStateOf(0) }
    val listState = rememberLazyListState()

    val upcoming = remember(reminders, doneIds) {
        reminders.orEmpty()
            .filter { it.id !in doneIds }
            .sortedWith(compareBy<Reminder> { it.dueAt }.thenBy { it.title.lowercase() })
    }
    val done = remember(reminders, doneIds) {
        reminders.orEmpty()
            .filter { it.id in doneIds }
            .sortedWith(compareByDescending<Reminder> { it.dueAt }.thenBy { it.title.lowercase() })
    }
    val upcomingByDate = remember(upcoming, zone) { upcoming.groupBy { dateOf(it.dueAt, zone) } }
    val doneByDate = remember(done, zone) { done.groupBy { dateOf(it.dueAt, zone) } }
    val eventCounts = remember(upcomingByDate) { upcomingByDate.mapValues { it.value.size } }

    val lastDue = upcomingByDate.keys.maxOrNull()?.takeIf { it > today } ?: today
    val span = ChronoUnit.DAYS.between(today, lastDue).coerceIn(0L, 30L).toInt().coerceAtLeast(13)
    val stripDays = remember(today, span) { (0..span).map { today.plusDays(it.toLong()) } }

    LaunchedEffect(scrollRequest) {
        if (scrollRequest > 0 && selectedTab == ReminderTab.UPCOMING) {
            val dates = upcomingByDate.keys.sorted()
            val target = dates.indexOfFirst { !it.isBefore(selectedDate) }
            if (target >= 0) listState.animateScrollToItem(target)
            else if (dates.isNotEmpty()) listState.animateScrollToItem(dates.lastIndex)
        }
    }

    Surface(color = MaterialTheme.colorScheme.background, modifier = modifier) {
        Box(Modifier.fillMaxSize().safeDrawingPadding(), contentAlignment = Alignment.TopCenter) {
            Column(Modifier.fillMaxSize().widthIn(max = 640.dp)) {
                Text(
                    stringResource(R.string.reminders_title),
                    style = MaterialTheme.typography.headlineMediumEmphasized,
                    modifier = Modifier
                        .padding(start = Spacing.Page, end = Spacing.Page, top = Spacing.Lg)
                        .semantics { heading() },
                )
                Spacer(Modifier.height(Spacing.Lg))
                ReminderTabRow(
                    selected = selectedTab,
                    onSelect = { tabName = it.name },
                )
                Spacer(Modifier.height(Spacing.Sm))

                when {
                    loadFailed -> Box(Modifier.weight(1f).fillMaxWidth().padding(bottom = 72.dp), contentAlignment = Alignment.Center) {
                        EmptyState(
                            R.drawable.ic_info,
                            stringResource(R.string.reminders_load_failed_title),
                            stringResource(R.string.reminders_load_failed_body),
                        )
                    }
                    reminders == null -> Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        Loading()
                    }
                    selectedTab == ReminderTab.UPCOMING && upcoming.isEmpty() -> Box(
                        Modifier.weight(1f).fillMaxWidth().padding(bottom = 72.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        EmptyState(
                            R.drawable.ic_notifications,
                            stringResource(R.string.reminders_empty_title),
                            stringResource(R.string.reminders_empty_body),
                        )
                    }
                    selectedTab == ReminderTab.DONE && done.isEmpty() -> Box(
                        Modifier.weight(1f).fillMaxWidth().padding(bottom = 72.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        EmptyState(
                            R.drawable.ic_check,
                            stringResource(R.string.reminders_done_empty_title),
                            stringResource(R.string.reminders_done_empty_body),
                        )
                    }
                    else -> {
                        val groups = if (selectedTab == ReminderTab.UPCOMING) upcomingByDate else doneByDate
                        val dates = if (selectedTab == ReminderTab.UPCOMING) groups.keys.sorted() else groups.keys.sortedDescending()
                        if (selectedTab == ReminderTab.UPCOMING) {
                            DateStrip(
                                days = stripDays,
                                selected = selectedDate,
                                eventCounts = eventCounts,
                                locale = locale,
                                onSelect = { date ->
                                    selectedDateIso = date.toString()
                                    scrollRequest++
                                },
                            )
                        }
                        SummaryRow(
                            count = if (selectedTab == ReminderTab.UPCOMING) upcoming.size else done.size,
                            done = selectedTab == ReminderTab.DONE,
                            totalPaise = if (selectedTab == ReminderTab.UPCOMING) upcoming.sumOf { it.amountPaise ?: 0L } else 0L,
                        )
                        LazyColumn(
                            state = listState,
                            modifier = Modifier.weight(1f).fillMaxWidth().testTag(RemindersTestTags.LIST),
                            contentPadding = PaddingValues(
                                start = Spacing.Page,
                                end = Spacing.Page,
                                top = Spacing.Md,
                                bottom = 128.dp,
                            ),
                            verticalArrangement = Arrangement.spacedBy(Spacing.Lg),
                        ) {
                            itemsIndexed(dates, key = { _, date -> "${selectedTab.name}-$date" }) { _, date ->
                                DateGroup(
                                    date = date,
                                    today = today,
                                    locale = locale,
                                    done = selectedTab == ReminderTab.DONE,
                                    items = groups.getValue(date),
                                    onToggleDone = onToggleDone,
                                    onOpenReminder = onOpenReminder,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ReminderTabRow(selected: ReminderTab, onSelect: (ReminderTab) -> Unit) {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.Page)
            .height(48.dp)
            .testTag(RemindersTestTags.TABS),
    ) {
        Row(Modifier.fillMaxSize().padding(4.dp).selectableGroup()) {
            ReminderTab.entries.forEach { tab ->
                val isSelected = tab == selected
                val upcoming = tab == ReminderTab.UPCOMING
                val background by animateColorAsState(
                    targetValue = if (isSelected) MaterialTheme.colorScheme.surfaceContainerLowest else Color.Transparent,
                    animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
                    label = "reminderTabBackground",
                )
                val foreground by animateColorAsState(
                    targetValue = if (isSelected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                    animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
                    label = "reminderTabForeground",
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxSize()
                        .clip(CircleShape)
                        .background(background)
                        .selectable(
                            selected = isSelected,
                            interactionSource = remember { MutableInteractionSource() },
                            indication = ripple(bounded = true),
                            role = Role.Tab,
                            onClick = { onSelect(tab) },
                        )
                        .testTag(if (upcoming) RemindersTestTags.TAB_UPCOMING else RemindersTestTags.TAB_DONE),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        stringResource(if (upcoming) R.string.reminders_tab_upcoming else R.string.reminders_tab_done),
                        style = MaterialTheme.typography.titleSmallEmphasized,
                        color = foreground,
                    )
                }
            }
        }
    }
}

@Composable
private fun DateStrip(
    days: List<LocalDate>,
    selected: LocalDate,
    eventCounts: Map<LocalDate, Int>,
    locale: Locale,
    onSelect: (LocalDate) -> Unit,
) {
    val entries = remember(days) {
        buildList {
            var previous: Month? = null
            days.forEachIndexed { index, date ->
                if (index > 0 && date.month != previous) add(StripEntry.MonthMark(date.month))
                add(StripEntry.DayEntry(date))
                previous = date.month
            }
        }
    }
    LazyRow(
        modifier = Modifier.fillMaxWidth().testTag(RemindersTestTags.DATE_STRIP),
        contentPadding = PaddingValues(horizontal = Spacing.Page),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        items(
            items = entries,
            key = {
                when (it) {
                    is StripEntry.MonthMark -> "month-${it.month}"
                    is StripEntry.DayEntry -> it.date.toString()
                }
            },
        ) { entry ->
            when (entry) {
                is StripEntry.MonthMark -> Box(Modifier.height(68.dp).padding(horizontal = 2.dp), contentAlignment = Alignment.Center) {
                    Text(
                        entry.month.getDisplayName(TextStyle.SHORT, locale),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                is StripEntry.DayEntry -> DayChip(
                    date = entry.date,
                    selected = entry.date == selected,
                    count = eventCounts[entry.date] ?: 0,
                    locale = locale,
                    onSelect = onSelect,
                )
            }
        }
    }
}

@Composable
private fun DayChip(
    date: LocalDate,
    selected: Boolean,
    count: Int,
    locale: Locale,
    onSelect: (LocalDate) -> Unit,
) {
    val background by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
        animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
        label = "dayChipBackground",
    )
    val foreground by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
        animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
        label = "dayChipForeground",
    )
    val weekday = date.dayOfWeek.getDisplayName(TextStyle.SHORT, locale)
    val spokenDate = "${date.dayOfWeek.getDisplayName(TextStyle.FULL, locale)} ${date.dayOfMonth} ${date.month.getDisplayName(TextStyle.FULL, locale)}"
    val spoken = if (count > 0) {
        "$spokenDate, " + pluralStringResource(R.plurals.reminders_count, count, count)
    } else {
        "$spokenDate, " + stringResource(R.string.reminders_day_no_items)
    }
    val dotColor = when {
        count == 0 -> Color.Transparent
        selected -> MaterialTheme.colorScheme.onPrimary
        else -> MaterialTheme.colorScheme.primary
    }
    Column(
        modifier = Modifier
            .width(48.dp)
            .height(68.dp)
            .clip(CircleShape)
            .background(background)
            .selectable(
                selected = selected,
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(bounded = true),
                role = Role.Tab,
                onClick = { onSelect(date) },
            )
            .semantics { contentDescription = spoken }
            .testTag(RemindersTestTags.day(date)),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            weekday,
            style = MaterialTheme.typography.labelSmall,
            color = foreground.copy(alpha = if (selected) 0.92f else 0.72f),
            maxLines = 1,
        )
        Spacer(Modifier.height(2.dp))
        Text(
            date.dayOfMonth.toString(),
            style = MaterialTheme.typography.titleMediumEmphasized.tabular(),
            color = foreground,
            maxLines = 1,
        )
        Spacer(Modifier.height(3.dp))
        Box(Modifier.size(5.dp).background(dotColor, CircleShape))
    }
}

@Composable
private fun SummaryRow(count: Int, done: Boolean, totalPaise: Long) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(start = Spacing.Page, end = Spacing.Page, top = Spacing.Md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            pluralStringResource(if (done) R.plurals.reminders_done_count else R.plurals.reminders_count, count, count),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        if (!done && totalPaise > 0) {
            val total = formatRupees(totalPaise)
            val spokenTotal = stringResource(R.string.reminders_total_content_description, total)
            Text(
                total,
                style = MaterialTheme.typography.titleMediumEmphasized.tabular(),
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.semantics { contentDescription = spokenTotal },
            )
        }
    }
}

@Composable
private fun DateGroup(
    date: LocalDate,
    today: LocalDate,
    locale: Locale,
    done: Boolean,
    items: List<Reminder>,
    onToggleDone: (Reminder) -> Unit,
    onOpenReminder: (Reminder) -> Unit,
) {
    val overdue = !done && date < today
    val isToday = !done && date == today
    val accent = if (overdue) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
    val dayLabel = when {
        overdue -> stringResource(R.string.reminders_overdue)
        date == today -> stringResource(R.string.reminders_today)
        date == today.plusDays(1) -> stringResource(R.string.reminders_tomorrow)
        else -> date.dayOfWeek.getDisplayName(TextStyle.SHORT, locale)
    }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
        Column(Modifier.width(64.dp).padding(top = Spacing.Xs), horizontalAlignment = Alignment.Start) {
            Text(
                date.dayOfMonth.toString(),
                style = MaterialTheme.typography.titleLargeEmphasized.tabular(),
                color = if (isToday || overdue) accent else MaterialTheme.colorScheme.onSurface,
            )
            Text(
                dayLabel,
                style = MaterialTheme.typography.labelMedium,
                color = if (isToday || overdue) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
            if (date.month != today.month) {
                Text(
                    date.month.getDisplayName(TextStyle.SHORT, locale),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        }
        Spacer(Modifier.width(Spacing.Md))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.Md)) {
            items.forEach { reminder ->
                ReminderCard(
                    reminder = reminder,
                    done = done,
                    onToggleDone = onToggleDone,
                    onOpenReminder = onOpenReminder,
                )
            }
        }
    }
}

@Composable
private fun ReminderCard(
    reminder: Reminder,
    done: Boolean,
    onToggleDone: (Reminder) -> Unit,
    onOpenReminder: (Reminder) -> Unit,
) {
    val openLabel = stringResource(R.string.reminders_open_content_description, reminder.title)
    val shape = MaterialTheme.shapes.large
    val (container, content, icon) = reminderVisuals(reminder.kind)
    Surface(
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .rowClickable(onClick = { onOpenReminder(reminder) }, onClickLabel = openLabel),
    ) {
        Column(Modifier.padding(Spacing.Lg)) {
            Row(verticalAlignment = Alignment.Top) {
                Box(
                    Modifier.size(48.dp).clip(RoundedCornerShape(16.dp)).background(container),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painterResource(icon),
                        contentDescription = null,
                        tint = content,
                        modifier = Modifier.size(24.dp),
                    )
                }
                Spacer(Modifier.width(Spacing.Md))
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            reminder.title,
                            style = MaterialTheme.typography.titleMediumEmphasized,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        reminder.amountPaise?.let { amount ->
                            Spacer(Modifier.width(Spacing.Sm))
                            Text(
                                formatRupees(amount),
                                style = MaterialTheme.typography.titleMediumEmphasized.tabular(),
                                maxLines = 1,
                            )
                        }
                    }
                    Text(
                        reminder.detail,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = Spacing.Md),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedButton(
                    onClick = { onToggleDone(reminder) },
                    shape = CircleShape,
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp),
                    modifier = Modifier.heightIn(min = 40.dp),
                ) {
                    Text(
                        stringResource(if (done) R.string.reminders_restore else R.string.reminders_mark_done),
                        style = MaterialTheme.typography.labelLargeEmphasized,
                    )
                }
                Spacer(Modifier.width(Spacing.Sm))
                FilledTonalButton(
                    onClick = { onOpenReminder(reminder) },
                    shape = CircleShape,
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp),
                    modifier = Modifier.heightIn(min = 40.dp),
                ) {
                    Text(
                        stringResource(R.string.reminders_open),
                        style = MaterialTheme.typography.labelLargeEmphasized,
                    )
                }
            }
        }
    }
}

@Composable
private fun reminderVisuals(kind: ReminderKind): Triple<Color, Color, Int> {
    val scheme = MaterialTheme.colorScheme
    return when (kind) {
        ReminderKind.PAYMENT -> Triple(scheme.primaryContainer, scheme.onPrimaryContainer, R.drawable.ic_receipt_long)
        ReminderKind.DELIVERY -> Triple(scheme.tertiaryContainer, scheme.onTertiaryContainer, R.drawable.ic_local_shipping)
        ReminderKind.EVENT -> Triple(scheme.secondaryContainer, scheme.onSecondaryContainer, R.drawable.ic_event)
        ReminderKind.EXPIRY -> Triple(scheme.secondaryContainer, scheme.onSecondaryContainer, R.drawable.ic_event)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Loading() {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.Md),
    ) {
        LoadingIndicator(Modifier.size(36.dp))
        Text(stringResource(R.string.reminders_loading), style = MaterialTheme.typography.bodyMedium)
    }
}

private fun dateOf(epochMillis: Long, zone: ZoneId): LocalDate =
    Instant.ofEpochMilli(epochMillis).atZone(zone).toLocalDate()
