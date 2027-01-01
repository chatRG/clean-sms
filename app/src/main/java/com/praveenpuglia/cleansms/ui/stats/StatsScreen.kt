package com.praveenpuglia.cleansms.ui.stats

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.praveenpuglia.cleansms.MessageCategory
import com.praveenpuglia.cleansms.R
import com.praveenpuglia.cleansms.ui.ConnectedChoiceRow
import com.praveenpuglia.cleansms.ui.DateFormats
import com.praveenpuglia.cleansms.ui.EmptyState
import com.praveenpuglia.cleansms.ui.components.BulletList
import com.praveenpuglia.cleansms.ui.components.ScreenHeader
import com.praveenpuglia.cleansms.ui.rememberIs24Hour
import com.praveenpuglia.cleansms.ui.rememberLocale
import com.praveenpuglia.cleansms.ui.rememberReducedMotion
import com.praveenpuglia.cleansms.ui.rowClickable
import com.praveenpuglia.cleansms.ui.snappyEffectsSpec
import com.praveenpuglia.cleansms.ui.theme.Spacing
import com.praveenpuglia.cleansms.ui.theme.tabular
import java.text.NumberFormat
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.roundToInt

object StatsTestTags {
    const val TOTAL_MESSAGES = "stats_total_messages"
    const val TOTAL_THREADS = "stats_total_threads"
    const val ACTIVITY = "stats_activity"
    const val CATEGORIES = "stats_categories"
    fun period(period: StatsPeriod) = "stats_period_${period.name.lowercase()}"
    fun category(category: MessageCategory) = "stats_category_${category.name.lowercase()}"
}

@Composable
fun StatsScreen(
    records: List<StatsMessageRecord>?,
    loadFailed: Boolean,
    onBack: (() -> Unit)?,
    nowMillis: Long = System.currentTimeMillis(),
) {
    var period by remember { mutableStateOf(StatsPeriod.THIRTY_DAYS) }
    val summary = remember(records, period, nowMillis) {
        records?.let { buildStatsSummary(it, period, nowMillis) }
    }

    Surface(color = MaterialTheme.colorScheme.background) {
        Box(Modifier.fillMaxSize().safeDrawingPadding(), contentAlignment = Alignment.TopCenter) {
            Column(Modifier.fillMaxHeight().widthIn(max = 640.dp).fillMaxWidth()) {
                ScreenHeader(
                    title = stringResource(R.string.stats_title),
                    onBack = onBack,
                    subtitle = stringResource(R.string.stats_private_note),
                )
                when {
                    loadFailed -> Box(
                        Modifier.weight(1f).fillMaxWidth().padding(bottom = 96.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        EmptyState(
                            R.drawable.ic_info,
                            stringResource(R.string.exp_stats_unavailable_title),
                            stringResource(R.string.stats_load_failed),
                        )
                    }
                    summary == null -> Box(
                        Modifier.weight(1f).fillMaxWidth(),
                        contentAlignment = Alignment.Center,
                    ) {
                        LoadingIndicator()
                    }
                    else -> StatsContent(
                        summary = summary,
                        period = period,
                        onPeriodChange = { period = it },
                    )
                }
            }
        }
    }
}

@Composable
private fun StatsContent(
    summary: StatsSummary,
    period: StatsPeriod,
    onPeriodChange: (StatsPeriod) -> Unit,
) {
    Column(Modifier.fillMaxSize()) {
        Box(Modifier.padding(start = Spacing.Page, end = Spacing.Page, top = Spacing.Lg)) {
            PeriodSelector(period, onPeriodChange)
        }
        if (summary.totalMessages == 0) {
            Box(
                Modifier.weight(1f).fillMaxWidth().padding(bottom = 120.dp),
                contentAlignment = Alignment.Center,
            ) {
                EmptyState(
                    R.drawable.ic_bar_chart,
                    stringResource(R.string.stats_empty_title),
                    stringResource(R.string.stats_empty_body),
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(start = Spacing.Page, top = Spacing.Xl, end = Spacing.Page, bottom = 128.dp),
                verticalArrangement = Arrangement.spacedBy(Spacing.Xl),
            ) {
                item { Totals(summary) }
                if (summary.activity.isNotEmpty()) item { ActivitySection(summary) }
                if (summary.categories.isNotEmpty()) item { CategorySection(summary) }
                item { NumberSection(summary) }
                item { InsightSection(summary) }
            }
        }
    }
}

@Composable
private fun PeriodSelector(selected: StatsPeriod, onSelected: (StatsPeriod) -> Unit) {
    val labels = listOf(
        Triple(StatsPeriod.SEVEN_DAYS, R.string.stats_period_7_days, R.string.exp_stats_period_7_days),
        Triple(StatsPeriod.THIRTY_DAYS, R.string.stats_period_30_days, R.string.exp_stats_period_30_days),
        Triple(StatsPeriod.NINETY_DAYS, R.string.stats_period_90_days, R.string.exp_stats_period_90_days),
        Triple(StatsPeriod.ALL_TIME, R.string.stats_period_all, R.string.exp_stats_period_all),
    )
    Box(Modifier.fillMaxWidth().selectableGroup()) {
        ConnectedChoiceRow(
            options = labels.map { it.first },
            selected = selected,
            onSelected = onSelected,
            itemModifier = { Modifier.testTag(StatsTestTags.period(it)) },
        ) { period, checked ->
            val entry = labels.first { it.first == period }
            val description = stringResource(entry.third)
            Text(
                stringResource(entry.second),
                style = if (checked) MaterialTheme.typography.labelLargeEmphasized else MaterialTheme.typography.labelLarge,
                maxLines = 1,
                modifier = Modifier.clearAndSetSemantics { contentDescription = description },
            )
        }
    }
}

@Composable
private fun Totals(summary: StatsSummary) {
    val locale = rememberLocale()
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = Spacing.Page, vertical = Spacing.Lg)) {
            Row(Modifier.fillMaxWidth()) {
                Total(
                    value = summary.totalMessages,
                    label = pluralStringResource(R.plurals.exp_stats_message_label, summary.totalMessages),
                    modifier = Modifier.weight(1f),
                    valueModifier = Modifier.testTag(StatsTestTags.TOTAL_MESSAGES),
                )
                Total(
                    value = summary.totalThreads,
                    label = pluralStringResource(R.plurals.exp_stats_thread_label, summary.totalThreads),
                    modifier = Modifier.weight(1f),
                    valueModifier = Modifier.testTag(StatsTestTags.TOTAL_THREADS),
                )
            }
            summary.oldestMessageDate?.let { oldest ->
                val millis = oldest.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
                Text(
                    text = stringResource(R.string.stats_since, DateFormats.dayDate(millis, locale)),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(top = Spacing.Md),
                )
            }
        }
    }
}

@Composable
private fun Total(
    value: Int,
    label: String,
    modifier: Modifier = Modifier,
    valueModifier: Modifier = Modifier,
) {
    // Show the total immediately, then glide briefly when it changes (e.g. a new period)
    val reducedMotion = rememberReducedMotion()
    val counter = remember { Animatable(value.toFloat()) }
    LaunchedEffect(value) {
        if (reducedMotion) counter.snapTo(value.toFloat()) else counter.animateTo(value.toFloat(), snappyEffectsSpec())
    }
    val shown by remember { derivedStateOf { counter.value.roundToInt() } }
    val locale = rememberLocale()
    val format = remember(locale) { NumberFormat.getIntegerInstance(locale) }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(Spacing.Xxs)) {
        Text(
            text = format.format(shown),
            color = MaterialTheme.colorScheme.primary,
            style = MaterialTheme.typography.displaySmallEmphasized.tabular(),
            modifier = valueModifier,
        )
        Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun ActivitySection(summary: StatsSummary) {
    Column(Modifier.testTag(StatsTestTags.ACTIVITY)) {
        SectionTitle(
            if (summary.activityIsMonthly) stringResource(R.string.stats_activity_monthly)
            else stringResource(R.string.stats_activity_daily)
        )
        Spacer(Modifier.height(Spacing.Md))
        ActivityChart(summary.activity)
    }
}

@Composable
private fun ActivityChart(points: List<StatsActivityPoint>) {
    val reducedMotion = rememberReducedMotion()
    val state = rememberLazyListState()
    var selectedIndex by remember(points) { mutableIntStateOf(points.lastIndex.coerceAtLeast(0)) }
    val maxCount = points.maxOfOrNull { it.count }?.coerceAtLeast(1) ?: 1
    // Headroom keeps the tallest bar off the top edge; a lone point gets extra so it reads as one bar, not a spike.
    val scaleMax = if (points.size <= 1) maxOf(maxCount * 1.6f, 4f) else maxCount * 1.15f
    val selected = points.getOrNull(selectedIndex)
    val locale = rememberLocale()
    val labelHeight = with(LocalDensity.current) { MaterialTheme.typography.labelSmall.lineHeight.toDp() }
    val baselineInset = Spacing.Xs + Spacing.Sm + labelHeight
    val baselineColor = MaterialTheme.colorScheme.outlineVariant

    LaunchedEffect(points) {
        if (points.isNotEmpty()) state.scrollToItem(points.lastIndex)
    }

    selected?.let {
        val selectedCount = NumberFormat.getIntegerInstance(locale).format(it.count)
        Text(
            text = pluralStringResource(R.plurals.exp_stats_activity_selection, it.count, it.accessibleLabel, selectedCount),
            color = MaterialTheme.colorScheme.onSurface,
            style = MaterialTheme.typography.bodyMediumEmphasized.tabular(),
            modifier = Modifier.padding(bottom = Spacing.Sm),
        )
    }
    Box(
        Modifier.fillMaxWidth().height(148.dp).drawBehind {
            val y = size.height - baselineInset.toPx()
            drawLine(baselineColor, Offset(0f, y), Offset(size.width, y), strokeWidth = 1.dp.toPx())
        }
    ) {
        LazyRow(
            state = state,
            modifier = Modifier.fillMaxSize(),
            horizontalArrangement = Arrangement.spacedBy(Spacing.Xxs),
        ) {
            itemsIndexed(points, key = { _, point -> point.accessibleLabel }) { index, point ->
                val selectedBar = index == selectedIndex
                val formattedCount = NumberFormat.getIntegerInstance(locale).format(point.count)
                val description = pluralStringResource(R.plurals.exp_stats_activity_selection, point.count, point.accessibleLabel, formattedCount)
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .width(48.dp)
                        .fillMaxHeight()
                        .clip(MaterialTheme.shapes.medium)
                        .rowClickable(onClick = { selectedIndex = index })
                        .semantics { contentDescription = description }
                        .padding(horizontal = Spacing.Xs, vertical = Spacing.Xs),
                ) {
                    Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.BottomCenter) {
                        // Bars rise once in ~140ms via a draw-only scaleY; no per-frame relayout and
                        // no multi-second spring. Reduced motion shows them at full height at once.
                        val targetFraction = (point.count.toFloat() / scaleMax).coerceIn(0f, 1f)
                        val grow = remember { Animatable(if (reducedMotion) 1f else 0f) }
                        LaunchedEffect(Unit) {
                            if (reducedMotion) grow.snapTo(1f) else grow.animateTo(1f, snappyEffectsSpec())
                        }
                        val barColor = when {
                            point.count == 0 -> MaterialTheme.colorScheme.outlineVariant
                            selectedBar -> MaterialTheme.colorScheme.primary
                            else -> MaterialTheme.colorScheme.primaryContainer
                        }
                        val barHeight = if (point.count == 0) 2.dp else (BAR_MAX_HEIGHT * targetFraction).coerceAtLeast(4.dp)
                        Box(
                            Modifier
                                .width(18.dp)
                                .height(barHeight)
                                .graphicsLayer {
                                    scaleY = if (point.count == 0) 1f else grow.value
                                    transformOrigin = TransformOrigin(0.5f, 1f)
                                }
                                .clip(BAR_SHAPE)
                                .background(barColor)
                        )
                    }
                    Text(
                        point.label,
                        color = if (selectedBar) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        style = (if (selectedBar) MaterialTheme.typography.labelSmallEmphasized else MaterialTheme.typography.labelSmall).tabular(),
                        maxLines = 1,
                        modifier = Modifier.padding(top = Spacing.Sm),
                    )
                }
            }
        }
    }
}

@Composable
private fun CategorySection(summary: StatsSummary) {
    val locale = rememberLocale()
    Column(Modifier.testTag(StatsTestTags.CATEGORIES)) {
        SectionTitle(stringResource(R.string.stats_categories))
        Spacer(Modifier.height(Spacing.Md))
        val reducedMotion = rememberReducedMotion()
        summary.categories.forEachIndexed { index, stats ->
            val fraction = stats.messages.toFloat() / summary.totalMessages.coerceAtLeast(1)
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Text(
                    categoryLabel(stats.category),
                    style = MaterialTheme.typography.titleMediumEmphasized,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    NumberFormat.getPercentInstance(locale).apply { maximumFractionDigits = 0 }.format(fraction),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium.tabular(),
                )
            }
            Text(
                stringResource(
                    R.string.stats_category_counts,
                    pluralStringResource(R.plurals.stats_message_count, stats.messages, stats.messages),
                    pluralStringResource(R.plurals.stats_thread_count, stats.threads, stats.threads),
                ),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall.tabular(),
                modifier = Modifier.padding(top = Spacing.Xxs),
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = Spacing.Sm)
                    .height(6.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                    .testTag(StatsTestTags.category(stats.category)),
            ) {
                val fill = animateFloatAsState(
                    targetValue = fraction,
                    animationSpec = if (reducedMotion) snap() else snappyEffectsSpec(),
                    label = "categoryShare",
                )
                Box(
                    Modifier
                        .fillMaxWidth()
                        .fillMaxHeight()
                        .graphicsLayer {
                            scaleX = fill.value
                            transformOrigin = TransformOrigin(0f, 0.5f)
                        }
                        .background(MaterialTheme.colorScheme.primary)
                )
            }
            if (index != summary.categories.lastIndex) Spacer(Modifier.height(Spacing.Lg))
        }
    }
}

@Composable
private fun NumberSection(summary: StatsSummary) {
    val rows = listOf(
        stringResource(R.string.stats_received) to summary.receivedMessages,
        stringResource(R.string.stats_sent) to summary.sentMessages,
        stringResource(R.string.stats_unread) to summary.unreadMessages,
        stringResource(R.string.stats_otps) to summary.otpMessages,
        stringResource(R.string.stats_spam) to summary.spamMessages,
    )
    Column {
        SectionTitle(stringResource(R.string.stats_more_numbers))
        Spacer(Modifier.height(Spacing.Sm))
        rows.forEachIndexed { index, (label, value) ->
            MetricRow(label, value)
            if (index != rows.lastIndex) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        }
    }
}

@Composable
private fun MetricRow(label: String, value: Int) {
    val locale = rememberLocale()
    Row(Modifier.fillMaxWidth().padding(vertical = Spacing.Md), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
        Text(
            NumberFormat.getIntegerInstance(locale).format(value),
            style = MaterialTheme.typography.bodyLargeEmphasized.tabular(),
        )
    }
}

@Composable
private fun InsightSection(summary: StatsSummary) {
    val locale = rememberLocale()
    val is24Hour = rememberIs24Hour()
    val points = listOfNotNull(
        summary.busiestDay?.let { stringResource(R.string.stats_busiest_day, dayName(it, locale)) },
        summary.busiestHour?.let { stringResource(R.string.stats_busiest_hour, hourRange(it, is24Hour, locale)) },
        stringResource(
            R.string.stats_average_per_day,
            NumberFormat.getNumberInstance(locale).apply { maximumFractionDigits = 1 }.format(summary.averagePerDay),
        ),
    )
    Column {
        SectionTitle(stringResource(R.string.stats_habits))
        Spacer(Modifier.height(Spacing.Sm))
        BulletList(
            points = points,
            style = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurfaceVariant),
        )
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleLargeEmphasized,
        modifier = Modifier.semantics { heading() },
    )
}

@Composable
private fun categoryLabel(category: MessageCategory): String = stringResource(
    when (category) {
        MessageCategory.PERSONAL -> R.string.category_personal
        MessageCategory.TRANSACTIONAL -> R.string.category_transactions
        MessageCategory.SERVICE -> R.string.category_service
        MessageCategory.PROMOTIONAL -> R.string.category_promotions
        MessageCategory.GOVERNMENT -> R.string.category_government
        MessageCategory.UNKNOWN -> R.string.category_unknown
    }
)

private fun dayName(day: DayOfWeek, locale: Locale): String = day.getDisplayName(TextStyle.FULL, locale)

private fun hourRange(hour: Int, is24Hour: Boolean, locale: Locale): String {
    val zone = ZoneId.systemDefault()
    val date = LocalDate.now(zone)
    fun formatted(value: Int): String = DateFormats.time(
        date.atTime(LocalTime.of(value % 24, 0)).atZone(zone).toInstant().toEpochMilli(),
        is24Hour,
        locale,
        zone,
    )
    return "${formatted(hour)}–${formatted(hour + 1)}"
}

private val BAR_MAX_HEIGHT = 84.dp
private val BAR_SHAPE = RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp)
