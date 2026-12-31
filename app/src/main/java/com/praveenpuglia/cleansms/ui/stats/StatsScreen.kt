package com.praveenpuglia.cleansms.ui.stats

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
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
import com.praveenpuglia.cleansms.ui.rowClickable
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
                    loadFailed -> StatsMessage(stringResource(R.string.stats_load_failed))
                    summary == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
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
            Box(Modifier.weight(1f).fillMaxWidth()) {
                EmptyState(
                    R.drawable.ic_bar_chart,
                    stringResource(R.string.stats_empty_title),
                    stringResource(R.string.stats_empty_body),
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = Spacing.Page, top = Spacing.Lg, end = Spacing.Page, bottom = Spacing.Xxl),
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
        StatsPeriod.SEVEN_DAYS to stringResource(R.string.stats_period_7_days),
        StatsPeriod.THIRTY_DAYS to stringResource(R.string.stats_period_30_days),
        StatsPeriod.NINETY_DAYS to stringResource(R.string.stats_period_90_days),
        StatsPeriod.ALL_TIME to stringResource(R.string.stats_period_all),
    )
    ConnectedChoiceRow(
        options = labels.map { it.first },
        selected = selected,
        onSelected = onSelected,
        itemModifier = { Modifier.testTag(StatsTestTags.period(it)) },
    ) { period, _ -> Text(labels.first { it.first == period }.second, maxLines = 1) }
}

@Composable
private fun Totals(summary: StatsSummary) {
    val locale = rememberLocale()
    Column {
        Row(Modifier.fillMaxWidth()) {
            Total(
                value = summary.totalMessages,
                label = stringResource(R.string.stats_messages),
                modifier = Modifier.weight(1f),
                valueModifier = Modifier.testTag(StatsTestTags.TOTAL_MESSAGES),
            )
            Total(
                value = summary.totalThreads,
                label = stringResource(R.string.stats_threads),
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
                modifier = Modifier.padding(top = Spacing.Sm),
            )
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
    // Counts up to the total when it first shows (and glides when the period changes)
    val counter = remember { Animatable(0f) }
    val spec = MaterialTheme.motionScheme.slowEffectsSpec<Float>()
    LaunchedEffect(value) { counter.animateTo(value.toFloat(), spec) }
    val shown = if (counter.isRunning) counter.value.roundToInt() else value
    val locale = rememberLocale()
    Column(modifier) {
        Text(
            text = NumberFormat.getIntegerInstance(locale).format(shown),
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
    val state = rememberLazyListState()
    var selectedIndex by remember(points) { mutableIntStateOf(points.lastIndex.coerceAtLeast(0)) }
    val maxCount = points.maxOfOrNull { it.count }?.coerceAtLeast(1) ?: 1
    val selected = points.getOrNull(selectedIndex)
    val locale = rememberLocale()

    LaunchedEffect(points) {
        if (points.isNotEmpty()) state.scrollToItem(points.lastIndex)
    }

    selected?.let {
        Text(
            text = stringResource(R.string.stats_activity_selection, it.accessibleLabel, NumberFormat.getIntegerInstance(locale).format(it.count)),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodyMedium.tabular(),
            modifier = Modifier.padding(bottom = Spacing.Sm),
        )
    }
    LazyRow(
        state = state,
        modifier = Modifier.fillMaxWidth().height(132.dp),
        horizontalArrangement = Arrangement.spacedBy(Spacing.Xxs),
    ) {
        itemsIndexed(points, key = { _, point -> point.accessibleLabel }) { index, point ->
            val selectedBar = index == selectedIndex
            val description = stringResource(R.string.stats_activity_selection, point.accessibleLabel, point.count)
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .width(48.dp)
                    .fillMaxHeight()
                    .clip(MaterialTheme.shapes.medium)
                    .rowClickable(onClick = { selectedIndex = index })
                    .semantics { contentDescription = description }
                    .padding(horizontal = Spacing.Sm, vertical = Spacing.Xs),
            ) {
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.BottomCenter) {
                    // Bars grow up from the baseline with a little spring, and re-grow when the period changes
                    val grow = remember { Animatable(0f) }
                    val growSpec = MaterialTheme.motionScheme.defaultSpatialSpec<Float>()
                    LaunchedEffect(point.count, maxCount) { grow.animateTo(point.count.toFloat() / maxCount, growSpec) }
                    Box(
                        Modifier
                            .width(18.dp)
                            .height((84.dp * grow.value).coerceAtLeast(3.dp))
                            .clip(MaterialTheme.shapes.small.copy(bottomStart = CornerSize(0), bottomEnd = CornerSize(0)))
                            .background(
                                if (selectedBar) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.primaryContainer
                            )
                    )
                }
                Text(
                    point.label,
                    color = if (selectedBar) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    style = (if (selectedBar) MaterialTheme.typography.labelSmallEmphasized else MaterialTheme.typography.labelSmall).tabular(),
                    modifier = Modifier.padding(top = Spacing.Sm),
                )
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
        summary.categories.forEachIndexed { index, stats ->
            val fraction = stats.messages.toFloat() / summary.totalMessages.coerceAtLeast(1)
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Text(
                    categoryLabel(stats.category),
                    style = MaterialTheme.typography.titleMedium,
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
                    .height(Spacing.Sm)
                    .clip(MaterialTheme.shapes.extraSmall)
                    .background(MaterialTheme.colorScheme.primaryContainer)
                    .testTag(StatsTestTags.category(stats.category)),
            ) {
                val fill by animateFloatAsState(fraction, MaterialTheme.motionScheme.defaultSpatialSpec(), label = "categoryShare")
                Box(
                    Modifier
                        .fillMaxWidth(fill)
                        .fillMaxHeight()
                        .background(MaterialTheme.colorScheme.primary)
                )
            }
            if (index != summary.categories.lastIndex) Spacer(Modifier.height(Spacing.Lg))
        }
    }
}

@Composable
private fun NumberSection(summary: StatsSummary) {
    Column {
        SectionTitle(stringResource(R.string.stats_more_numbers))
        Spacer(Modifier.height(Spacing.Sm))
        MetricRow(stringResource(R.string.stats_received), summary.receivedMessages)
        MetricRow(stringResource(R.string.stats_sent), summary.sentMessages)
        MetricRow(stringResource(R.string.stats_unread), summary.unreadMessages)
        MetricRow(stringResource(R.string.stats_otps), summary.otpMessages)
        MetricRow(stringResource(R.string.stats_spam), summary.spamMessages)
    }
}

@Composable
private fun MetricRow(label: String, value: Int) {
    val locale = rememberLocale()
    Row(Modifier.fillMaxWidth().padding(vertical = Spacing.Sm), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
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
private fun StatsMessage(message: String) {
    Box(Modifier.fillMaxSize().padding(Spacing.Xxl), contentAlignment = Alignment.Center) {
        Text(message, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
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
