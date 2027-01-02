package com.cleanersms.ui.reminders

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.cleanersms.R
import com.cleanersms.reminders.Reminder
import com.cleanersms.reminders.ReminderKind
import com.cleanersms.ui.EmptyState
import com.cleanersms.ui.quickEffectsSpec
import com.cleanersms.ui.rememberLocale
import com.cleanersms.ui.rememberReducedMotion
import com.cleanersms.ui.rowClickable
import com.cleanersms.ui.snappyEffectsSpec
import com.cleanersms.ui.snappySpatialSpec
import com.cleanersms.ui.theme.Spacing
import com.cleanersms.ui.theme.tabular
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
    const val DATE_STRIP = "reminders_date_strip"
    const val LIST = "reminders_list"
    fun day(date: LocalDate) = "reminders_day_$date"
    fun group(date: LocalDate) = "reminders_group_$date"
    fun markDone(id: String) = "reminders_mark_done_$id"
    fun restore(id: String) = "reminders_restore_$id"
}

/**
 * Index of the date group the timeline opens on: today's group when there is one, otherwise the
 * next upcoming group, otherwise the most recent (last) group when every reminder is overdue.
 */
internal fun reminderAnchorIndex(dates: List<LocalDate>, today: LocalDate): Int {
    if (dates.isEmpty()) return 0
    val next = dates.indexOfFirst { !it.isBefore(today) }
    return if (next >= 0) next else dates.lastIndex
}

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
@OptIn(ExperimentalFoundationApi::class)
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
    var selectedDateIso by rememberSaveable { mutableStateOf(today.toString()) }
    val selectedDate = LocalDate.parse(selectedDateIso)
    var scrollRequest by remember { mutableIntStateOf(0) }
    var anchored by rememberSaveable { mutableStateOf(false) }
    val listState = rememberLazyListState()

    val ordered = remember(reminders) {
        reminders.orEmpty()
            .sortedWith(compareBy<Reminder> { it.dueAt }.thenBy { it.title.lowercase() })
    }
    val active = remember(ordered, doneIds) { ordered.filter { it.id !in doneIds } }
    val groupsByDate = remember(ordered, zone) { ordered.groupBy { dateOf(it.dueAt, zone) } }
    val dates = remember(groupsByDate) { groupsByDate.keys.sorted() }
    val activeByDate = remember(active, zone) { active.groupBy { dateOf(it.dueAt, zone) } }
    val eventCounts = remember(activeByDate) { activeByDate.mapValues { it.value.size } }

    val lastDue = activeByDate.keys.maxOrNull()?.takeIf { it > today } ?: today
    val span = ChronoUnit.DAYS.between(today, lastDue).coerceIn(0L, 30L).toInt().coerceAtLeast(13)
    val stripDays = remember(today, span) { (0..span).map { today.plusDays(it.toLong()) } }

    LaunchedEffect(scrollRequest) {
        if (scrollRequest > 0) {
            val target = dates.indexOfFirst { !it.isBefore(selectedDate) }
            if (target >= 0) listState.animateScrollToItem(target)
            else if (dates.isNotEmpty()) listState.animateScrollToItem(dates.lastIndex)
        }
    }

    // Open the timeline at today (or the next upcoming group) once reminders have arrived. This runs
    // once per screen instance, so later user scrolling and done toggles are never re-anchored.
    LaunchedEffect(reminders != null, dates, anchored) {
        if (!anchored && reminders != null && dates.isNotEmpty()) {
            selectedDateIso = today.toString()
            listState.scrollToItem(reminderAnchorIndex(dates, today))
            anchored = true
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
                    ordered.isEmpty() -> Box(
                        Modifier.weight(1f).fillMaxWidth().padding(bottom = 72.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        EmptyState(
                            R.drawable.ic_notifications,
                            stringResource(R.string.reminders_empty_title),
                            stringResource(R.string.reminders_empty_body),
                        )
                    }
                    else -> {
                        DateStrip(
                            days = stripDays,
                            selected = selectedDate,
                            eventCounts = eventCounts,
                            locale = locale,
                            onSelect = { date ->
                                selectedDateIso = date.toString()
                                anchored = true
                                scrollRequest++
                            },
                        )
                        SummaryRow(
                            count = active.size,
                            totalPaise = active.sumOf { it.amountPaise ?: 0L },
                        )
                        LazyColumn(
                            state = listState,
                            modifier = Modifier.weight(1f).fillMaxWidth().testTag(RemindersTestTags.LIST),
                            contentPadding = PaddingValues(
                                start = Spacing.Page,
                                end = Spacing.Page,
                                top = Spacing.Sm,
                                bottom = 128.dp,
                            ),
                            verticalArrangement = Arrangement.spacedBy(Spacing.Md),
                        ) {
                            itemsIndexed(dates, key = { _, date -> "date-$date" }) { _, date ->
                                Column(
                                    Modifier.animateItem(
                                        fadeInSpec = snappyEffectsSpec(),
                                        placementSpec = snappySpatialSpec(),
                                        fadeOutSpec = quickEffectsSpec(),
                                    )
                                ) {
                                    DateGroup(
                                        date = date,
                                        today = today,
                                        locale = locale,
                                        doneIds = doneIds,
                                        items = groupsByDate.getValue(date),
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
    val reducedMotion = rememberReducedMotion()
    val colorSpec = if (reducedMotion) snap<Color>() else quickEffectsSpec()
    val background by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
        animationSpec = colorSpec,
        label = "dayChipBackground",
    )
    val foreground by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
        animationSpec = colorSpec,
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
private fun SummaryRow(count: Int, totalPaise: Long) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(start = Spacing.Page, end = Spacing.Page, top = Spacing.Sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            pluralStringResource(R.plurals.reminders_count, count, count),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        if (totalPaise > 0) {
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
    doneIds: Set<String>,
    items: List<Reminder>,
    onToggleDone: (Reminder) -> Unit,
    onOpenReminder: (Reminder) -> Unit,
) {
    val hasActive = items.any { it.id !in doneIds }
    val overdue = hasActive && date < today
    val isToday = hasActive && date == today
    val accent = if (overdue) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
    val dayLabel = when {
        overdue -> stringResource(R.string.reminders_overdue)
        date == today -> stringResource(R.string.reminders_today)
        date == today.plusDays(1) -> stringResource(R.string.reminders_tomorrow)
        else -> date.dayOfWeek.getDisplayName(TextStyle.SHORT, locale)
    }
    Row(Modifier.fillMaxWidth().testTag(RemindersTestTags.group(date)), verticalAlignment = Alignment.Top) {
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
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.Sm)) {
            items.forEach { reminder ->
                ReminderCard(
                    reminder = reminder,
                    done = reminder.id in doneIds,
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
    val shape = MaterialTheme.shapes.medium
    val (container, content, icon) = reminderVisuals(reminder.kind)
    val reducedMotion = rememberReducedMotion()
    val colorSpec = if (reducedMotion) snap<Color>() else quickEffectsSpec()
    // Done cards step down to a quieter surface; everything eases so the toggle never snaps.
    val containerColor by animateColorAsState(
        targetValue = if (done) MaterialTheme.colorScheme.surfaceContainerLow else MaterialTheme.colorScheme.surfaceContainerLowest,
        animationSpec = colorSpec,
        label = "reminderCardContainer",
    )
    val borderColor by animateColorAsState(
        targetValue = MaterialTheme.colorScheme.outlineVariant.copy(alpha = if (done) 0.3f else 0.55f),
        animationSpec = colorSpec,
        label = "reminderCardBorder",
    )
    val tileColor by animateColorAsState(
        targetValue = if (done) MaterialTheme.colorScheme.surfaceContainerHigh else container,
        animationSpec = colorSpec,
        label = "reminderTile",
    )
    val tileContent by animateColorAsState(
        targetValue = if (done) MaterialTheme.colorScheme.onSurfaceVariant else content,
        animationSpec = colorSpec,
        label = "reminderTileContent",
    )
    val ink by animateColorAsState(
        targetValue = if (done) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
        animationSpec = colorSpec,
        label = "reminderInk",
    )
    val detailColor by animateColorAsState(
        targetValue = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = if (done) 0.75f else 1f),
        animationSpec = colorSpec,
        label = "reminderDetail",
    )
    Surface(
        shape = shape,
        color = containerColor,
        border = BorderStroke(1.dp, borderColor),
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .rowClickable(onClick = { onOpenReminder(reminder) }, onClickLabel = openLabel),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(Spacing.Lg),
            verticalAlignment = Alignment.Top,
        ) {
            Box(
                Modifier.size(32.dp).clip(RoundedCornerShape(10.dp)).background(tileColor),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painterResource(icon),
                    contentDescription = null,
                    tint = tileContent,
                    modifier = Modifier.size(18.dp),
                )
            }
            Spacer(Modifier.width(Spacing.Md))
            Column(Modifier.weight(1f)) {
                Text(
                    reminder.title,
                    style = MaterialTheme.typography.titleSmallEmphasized,
                    color = ink,
                    textDecoration = if (done) TextDecoration.LineThrough else null,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(Spacing.Xxs))
                Text(
                    reminder.detail,
                    style = MaterialTheme.typography.bodySmall,
                    color = detailColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                reminder.amountPaise?.let { amount ->
                    Spacer(Modifier.height(Spacing.Xs))
                    Text(
                        formatRupees(amount),
                        style = MaterialTheme.typography.titleSmallEmphasized.tabular(),
                        color = ink,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Spacer(Modifier.width(Spacing.Md))
            ReminderDoneButton(
                id = reminder.id,
                done = done,
                onClick = { onToggleDone(reminder) },
                modifier = Modifier.align(Alignment.CenterVertically),
            )
        }
    }
}

/**
 * Circular mark-done / restore action: a 44dp outlined circle (filled tonal once done) inside a
 * 48dp touch target, so the control reads as a round icon button in both states.
 */
@Composable
private fun ReminderDoneButton(
    id: String,
    done: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val reducedMotion = rememberReducedMotion()
    val colorSpec = if (reducedMotion) snap<Color>() else quickEffectsSpec()
    val containerColor by animateColorAsState(
        targetValue = if (done) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent,
        animationSpec = colorSpec,
        label = "reminderDoneContainer",
    )
    val contentColor by animateColorAsState(
        targetValue = if (done) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
        animationSpec = colorSpec,
        label = "reminderDoneContent",
    )
    val borderColor by animateColorAsState(
        targetValue = if (done) Color.Transparent else MaterialTheme.colorScheme.outlineVariant,
        animationSpec = colorSpec,
        label = "reminderDoneBorder",
    )
    val label = stringResource(if (done) R.string.reminders_restore else R.string.reminders_mark_done)
    Box(
        modifier = modifier
            .size(48.dp)
            .clip(CircleShape)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(bounded = true),
                role = Role.Button,
                onClick = onClick,
            )
            .testTag(if (done) RemindersTestTags.restore(id) else RemindersTestTags.markDone(id)),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(CircleShape)
                .background(containerColor)
                .border(1.dp, borderColor, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painterResource(if (done) R.drawable.ic_undo else R.drawable.ic_done_all),
                contentDescription = label,
                tint = contentColor,
                modifier = Modifier.size(20.dp),
            )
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
