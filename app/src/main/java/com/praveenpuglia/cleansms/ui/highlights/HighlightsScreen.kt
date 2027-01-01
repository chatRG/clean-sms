package com.praveenpuglia.cleansms.ui.highlights

import android.text.format.DateFormat
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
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
import com.praveenpuglia.cleansms.WhatsNew
import com.praveenpuglia.cleansms.highlights.AccountBalance
import com.praveenpuglia.cleansms.highlights.AmountPrivacy
import com.praveenpuglia.cleansms.highlights.Channel
import com.praveenpuglia.cleansms.highlights.Direction
import com.praveenpuglia.cleansms.highlights.Instrument
import com.praveenpuglia.cleansms.highlights.MoneyEntry
import com.praveenpuglia.cleansms.highlights.MoneyLedger
import com.praveenpuglia.cleansms.ui.ConnectedChoiceRow
import com.praveenpuglia.cleansms.ui.ContactAvatar
import com.praveenpuglia.cleansms.ui.DateFormats
import com.praveenpuglia.cleansms.ui.EmptyState
import com.praveenpuglia.cleansms.ui.EmptyStateCompact
import com.praveenpuglia.cleansms.ui.NewDot
import com.praveenpuglia.cleansms.ui.components.AppIconButton
import com.praveenpuglia.cleansms.ui.components.ScreenHeader
import com.praveenpuglia.cleansms.ui.rememberIs24Hour
import com.praveenpuglia.cleansms.ui.rememberLocale
import com.praveenpuglia.cleansms.ui.rowClickable
import com.praveenpuglia.cleansms.ui.theme.Spacing
import com.praveenpuglia.cleansms.ui.theme.moneyColors
import com.praveenpuglia.cleansms.ui.theme.tabular
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.roundToLong
import kotlinx.coroutines.launch

/** The Highlights tab: what the parser read from this phone's messages, marked experimental throughout. */
@Composable
fun HighlightsScreen(
    entries: List<MoneyEntry>?,
    loadFailed: Boolean,
    onOpenMoney: () -> Unit,
    onOpenEntry: (MoneyEntry) -> Unit,
    onOpenSettings: () -> Unit,
) {
    Surface(color = MaterialTheme.colorScheme.background) {
        Box(Modifier.fillMaxSize().safeDrawingPadding(), contentAlignment = Alignment.TopCenter) {
            Column(Modifier.fillMaxHeight().widthIn(max = 640.dp).fillMaxWidth()) {
                Header(onOpenSettings)
                when {
                    loadFailed -> Box(
                        Modifier.weight(1f).fillMaxWidth().padding(bottom = 96.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        EmptyState(
                            R.drawable.ic_info,
                            stringResource(R.string.exp_stats_highlights_unavailable_title),
                            stringResource(R.string.highlights_load_failed),
                        )
                    }
                    entries == null -> Box(
                        Modifier.weight(1f).fillMaxWidth(),
                        contentAlignment = Alignment.Center,
                    ) { Loading() }
                    entries.isEmpty() -> Box(
                        Modifier.weight(1f).fillMaxWidth().padding(bottom = 96.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        EmptyState(
                            R.drawable.ic_lightbulb,
                            stringResource(R.string.exp_stats_highlights_empty_title),
                            stringResource(R.string.exp_stats_highlights_empty_body),
                        )
                    }
                    else -> LazyColumn(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        contentPadding = PaddingValues(start = Spacing.Page, top = Spacing.Lg, end = Spacing.Page, bottom = 128.dp),
                        verticalArrangement = Arrangement.spacedBy(Spacing.Lg),
                    ) {
                        item { MoneyCard(entries, onOpenMoney, onOpenEntry) }
                    }
                }
            }
        }
    }
}

@Composable
private fun Header(onOpenSettings: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(start = Spacing.Page, end = Spacing.Page, top = Spacing.Lg),
        verticalArrangement = Arrangement.spacedBy(Spacing.Sm),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(R.string.highlights_title),
                style = MaterialTheme.typography.headlineMediumEmphasized,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).semantics { heading() },
            )
            HideAmountsButton()
            MoreMenu(onOpenSettings)
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.Sm),
        ) {
            ExperimentalChip()
            Text(
                stringResource(R.string.exp_stats_highlights_note),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

/** The small tonal marker that keeps every Highlights surface honest about being experimental. */
@Composable
private fun ExperimentalChip() {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
    ) {
        Text(
            stringResource(R.string.highlights_experimental),
            style = MaterialTheme.typography.labelMediumEmphasized,
            modifier = Modifier.padding(horizontal = Spacing.Md, vertical = Spacing.Xs),
        )
    }
}

/** Privacy mode's switch: shows or hides every amount on the Highlights screens. */
@Composable
private fun HideAmountsButton() {
    val context = LocalContext.current
    val hidden = AmountPrivacy.hidden
    AppIconButton(
        onClick = { AmountPrivacy.toggle(context) },
        icon = painterResource(if (hidden) R.drawable.ic_visibility_off else R.drawable.ic_visibility),
        contentDescription = stringResource(if (hidden) R.string.highlights_show_amounts else R.string.highlights_hide_amounts),
    )
}

/** Highlights' overflow menu: Settings for now, Highlights shortcuts later. */
@Composable
private fun MoreMenu(onOpenSettings: () -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        AppIconButton(
            onClick = { expanded = true },
            icon = painterResource(R.drawable.ic_more_vert),
            contentDescription = stringResource(R.string.main_more_options),
        )
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.settings_title)) },
                leadingIcon = { Icon(painterResource(R.drawable.ic_settings), contentDescription = null) },
                onClick = {
                    expanded = false
                    onOpenSettings()
                },
                trailingIcon = { if (WhatsNew.unseen) NewDot() },
            )
        }
    }
}

/** A masked amount reads as "Amount hidden" to TalkBack, not as a row of bullets. */
@Composable
private fun Modifier.hiddenAmount(): Modifier {
    if (!AmountPrivacy.hidden) return this
    val description = stringResource(R.string.highlights_amount_hidden)
    return semantics { contentDescription = description }
}

@Composable
private fun Loading() {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.Md)) {
        LoadingIndicator(Modifier.size(36.dp))
        Text(stringResource(R.string.highlights_loading), style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun MoneyCard(entries: List<MoneyEntry>, onOpenMoney: () -> Unit, onOpenEntry: (MoneyEntry) -> Unit) {
    val month = YearMonth.now()
    val locale = rememberLocale()
    val (spent, received) = remember(entries, month) { MoneyLedger.totals(entries, month.startMillis(), month.plusMonths(1).startMillis()) }
    val balances = remember(entries) { MoneyLedger.balances(entries).take(MAX_BALANCES) }
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(Modifier.fillMaxWidth()) {
            Row(
                Modifier.fillMaxWidth().padding(start = Spacing.Page, end = Spacing.Sm, top = Spacing.Sm),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    stringResource(R.string.highlights_money),
                    style = MaterialTheme.typography.titleLargeEmphasized,
                    modifier = Modifier.weight(1f).semantics { heading() },
                )
                if (entries.isNotEmpty()) {
                    TextButton(onClick = onOpenMoney, shapes = ButtonDefaults.shapes()) {
                        Text(stringResource(R.string.highlights_see_all))
                    }
                }
            }
            if (entries.isEmpty()) {
                EmptyStateCompact(
                    title = stringResource(R.string.highlights_money_empty_title),
                    body = stringResource(R.string.highlights_money_empty),
                    icon = R.drawable.ic_inbox,
                    modifier = Modifier.fillMaxWidth().padding(Spacing.Lg),
                )
            } else {
                Text(
                    stringResource(R.string.highlights_month_so_far, month.format(DateTimeFormatter.ofPattern("LLLL", locale))),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = Spacing.Page),
                )
                Totals(spent, received, Modifier.padding(horizontal = Spacing.Page, vertical = Spacing.Md))
                balances.forEach { BalanceRow(it) }
                HorizontalDivider(
                    Modifier.padding(horizontal = Spacing.Page, vertical = Spacing.Sm),
                    color = MaterialTheme.colorScheme.outlineVariant,
                )
                Text(
                    stringResource(R.string.highlights_latest),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = Spacing.Page, end = Spacing.Page, top = Spacing.Xs),
                )
                entries.take(MAX_RECENT).forEach { MoneyRow(it, timeOnly = false, showAccount = true, onClick = { onOpenEntry(it) }) }
            }
        }
    }
}

@Composable
private fun Totals(spentPaise: Long, receivedPaise: Long, modifier: Modifier = Modifier) {
    val money = moneyColors()
    Row(modifier.fillMaxWidth()) {
        Figure(stringResource(R.string.money_spent), spentPaise, money.debit, Modifier.weight(1f))
        Figure(stringResource(R.string.money_received), receivedPaise, money.credit, Modifier.weight(1f))
    }
}

@Composable
private fun Figure(label: String, paise: Long, color: Color, modifier: Modifier) {
    // Counts up to the total when it first shows (and glides when it changes), then settles on the exact value
    val counter = remember { Animatable(0f) }
    val spec = MaterialTheme.motionScheme.slowEffectsSpec<Float>()
    LaunchedEffect(paise) { counter.animateTo(paise.toFloat(), spec) }
    // Whole rupees while counting so the figure does not jitter on the way to its exact value
    val shown = if (counter.isRunning) (counter.value / 100f).roundToLong() * 100 else paise
    Column(modifier) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(
            AmountPrivacy.rupees(shown),
            style = MaterialTheme.typography.headlineSmallEmphasized.tabular(),
            color = color,
            modifier = Modifier.hiddenAmount(),
        )
    }
}

@Composable
private fun BalanceRow(balance: AccountBalance) {
    Row(Modifier.fillMaxWidth().padding(horizontal = Spacing.Page, vertical = Spacing.Sm), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(sourceLabel(balance.institution.name, balance.instrument, balance.accountTail), style = MaterialTheme.typography.bodyLarge)
            Text(
                stringResource(R.string.money_balance_as_of, whenLabel(balance.asOf, withTime = true)),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Text(
            AmountPrivacy.rupees(balance.balancePaise),
            style = MaterialTheme.typography.titleMediumEmphasized.tabular(),
            modifier = Modifier.hiddenAmount(),
        )
    }
}

/** One transaction; tapping it opens the SMS it was read from. */
@Composable
private fun MoneyRow(entry: MoneyEntry, timeOnly: Boolean, showAccount: Boolean, onClick: () -> Unit) {
    val txn = entry.txn
    val credit = txn.direction == Direction.CREDIT
    val money = moneyColors()
    val locale = rememberLocale()
    val is24Hour = rememberIs24Hour()
    val amountColor = when {
        entry.ownTransfer -> MaterialTheme.colorScheme.onSurfaceVariant
        credit -> money.credit
        else -> money.debit
    }
    val openLabel = stringResource(R.string.money_open_entry)
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .rowClickable(onClick = onClick, onClickLabel = openLabel)
            .padding(horizontal = Spacing.Page, vertical = Spacing.Md),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.Lg),
    ) {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceContainerHighest,
            contentColor = amountColor,
            modifier = Modifier.size(40.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                val icon = when {
                    entry.ownTransfer -> R.drawable.ic_sync_alt
                    credit -> R.drawable.ic_south_west
                    else -> R.drawable.ic_north_east
                }
                Icon(painterResource(icon), contentDescription = null, modifier = Modifier.size(20.dp))
            }
        }
        Column(Modifier.weight(1f)) {
            Text(title(entry), style = MaterialTheme.typography.titleMediumEmphasized, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                listOfNotNull(
                    if (showAccount) accountLabel(entry) else null,
                    channelLabel(txn.channel),
                    if (timeOnly) DateFormats.time(entry.date, is24Hour, locale) else whenLabel(entry.date, withTime = true),
                ).joinToString(" · "),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (entry.ownTransfer) {
                Text(stringResource(R.string.money_own_transfer), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        val amount = AmountPrivacy.rupees(txn.amountPaise)
        Text(
            stringResource(if (credit) R.string.money_credit else R.string.money_debit, amount),
            style = MaterialTheme.typography.titleMediumEmphasized.tabular(),
            color = amountColor,
            modifier = Modifier.hiddenAmount(),
        )
    }
}

@Composable
private fun title(entry: MoneyEntry): String = when {
    entry.txn.cardBillPayment -> stringResource(R.string.money_card_bill_payment)
    entry.txn.topUp && entry.txn.instrument == Instrument.FASTAG -> stringResource(R.string.money_fastag_recharge)
    entry.txn.topUp && (entry.txn.instrument == Instrument.WALLET || entry.txn.counterparty == null) -> stringResource(R.string.money_wallet_top_up)
    entry.txn.counterparty != null -> entry.txn.counterparty
    entry.txn.channel == Channel.ATM -> stringResource(R.string.money_atm_withdrawal)
    entry.txn.direction == Direction.CREDIT -> stringResource(R.string.money_credited)
    else -> stringResource(R.string.money_debited)
}

@Composable
private fun accountLabel(entry: MoneyEntry): String = sourceLabel(entry.institution.name, entry.txn.instrument, entry.txn.accountTail)

/** "HDFC Bank ••4521", "HDFC Bank card ••4521", "ICICI Bank FASTag ••1234", "Paytm wallet". */
@Composable
private fun sourceLabel(name: String, instrument: Instrument, tail: String): String = when {
    instrument == Instrument.CARD -> stringResource(R.string.money_card, name, tail)
    instrument == Instrument.FASTAG && tail.isNotEmpty() -> stringResource(R.string.money_fastag, name, tail)
    instrument == Instrument.FASTAG -> stringResource(R.string.money_fastag_untagged, name)
    instrument == Instrument.WALLET -> stringResource(R.string.money_wallet, name)
    else -> stringResource(R.string.money_account, name, tail)
}

@Composable
private fun channelLabel(channel: Channel?): String? = when (channel) {
    null, Channel.CARD -> null // the account label already says "card"
    Channel.AUTO_DEBIT -> stringResource(R.string.money_channel_auto_debit)
    else -> channel.name
}

/** "9:12 AM" (or "Today" without [withTime]), "Yesterday", "Thu, 27 Nov". */
@Composable
private fun whenLabel(millis: Long, withTime: Boolean): String {
    val locale = rememberLocale()
    val is24Hour = rememberIs24Hour()
    val day = millis.toLocalDate()
    val today = LocalDate.now()
    return when (day) {
        today -> if (withTime) DateFormats.time(millis, is24Hour, locale) else stringResource(R.string.date_today)
        today.minusDays(1) -> stringResource(R.string.date_yesterday)
        else -> "${DateFormats.shortWeekday(millis, locale)}, ${DateFormats.shortDate(millis, locale)}"
    }
}

@Composable
private fun dayLabel(day: LocalDate): String {
    val zone = ZoneId.systemDefault()
    val millis = day.atStartOfDay(zone).toInstant().toEpochMilli()
    return DateFormats.dayLabel(
        timestamp = millis,
        nowMillis = System.currentTimeMillis(),
        locale = rememberLocale(),
        zone = zone,
        todayLabel = stringResource(R.string.date_today),
        yesterdayLabel = stringResource(R.string.date_yesterday),
    )
}

private fun Long.toLocalDate(): LocalDate = Instant.ofEpochMilli(this).atZone(ZoneId.systemDefault()).toLocalDate()

private fun YearMonth.startMillis(): Long = atDay(1).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()

private const val MAX_BALANCES = 3
private const val MAX_RECENT = 3

/** Every transaction, a month at a time, filterable by account and direction. */
@Composable
fun MoneyScreen(
    entries: List<MoneyEntry>?,
    loadFailed: Boolean,
    onBack: () -> Unit,
    onOpenEntry: (MoneyEntry) -> Unit,
) {
    var month by rememberSaveable { mutableStateOf(YearMonth.now()) }
    var accounts by rememberSaveable { mutableStateOf(emptySet<String>()) }
    var direction by rememberSaveable { mutableStateOf<Direction?>(null) }
    var filtering by rememberSaveable { mutableStateOf(false) }
    val listState = rememberLazyListState()
    val monthEntries = remember(entries, month) { entries.orEmpty().filter { YearMonth.from(it.date.toLocalDate()) == month } }
    val choices = remember(monthEntries) { monthEntries.groupBy(::accountKey).map { (key, list) -> AccountChoice(key, list.first(), list.size) } }
    // Only accounts with transactions this month can be picked; picking none shows them all
    val picked = accounts.filter { key -> choices.any { it.key == key } }.toSet()
    val filtered = picked.isNotEmpty() || direction != null
    LaunchedEffect(month, picked, direction) { listState.scrollToItem(0) }

    Surface(color = MaterialTheme.colorScheme.background) {
        Box(Modifier.fillMaxSize().safeDrawingPadding(), contentAlignment = Alignment.TopCenter) {
            Column(Modifier.fillMaxHeight().widthIn(max = 640.dp).fillMaxWidth()) {
                ScreenHeader(
                    title = stringResource(R.string.highlights_money),
                    onBack = onBack,
                    subtitle = stringResource(R.string.exp_stats_money_subtitle),
                    actions = {
                        HideAmountsButton()
                        if (entries != null) {
                            AppIconButton(onClick = { filtering = true }) {
                                BadgedBox(badge = { if (filtered) Badge() }) {
                                    Icon(painterResource(R.drawable.ic_filter_list), contentDescription = stringResource(R.string.money_filter))
                                }
                            }
                        }
                    },
                )
                when {
                    loadFailed -> Box(
                        Modifier.weight(1f).fillMaxWidth().padding(bottom = 80.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        EmptyState(
                            R.drawable.ic_info,
                            stringResource(R.string.exp_stats_money_unavailable_title),
                            stringResource(R.string.highlights_load_failed),
                        )
                    }
                    entries == null -> Box(
                        Modifier.weight(1f).fillMaxWidth(),
                        contentAlignment = Alignment.Center,
                    ) { Loading() }
                    else -> Column(Modifier.weight(1f).fillMaxWidth()) {
                        Box(Modifier.padding(start = Spacing.Page, top = Spacing.Md)) { ExperimentalChip() }
                        MonthBar(month) { month = it }
                        val inAccounts = if (picked.isEmpty()) monthEntries else monthEntries.filter { accountKey(it) in picked }
                        val (spent, received) = remember(inAccounts) { MoneyLedger.totals(inAccounts, Long.MIN_VALUE, Long.MAX_VALUE) }
                        Surface(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.Page, vertical = Spacing.Sm),
                            shape = MaterialTheme.shapes.extraLarge,
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                        ) {
                            Totals(spent, received, Modifier.padding(horizontal = Spacing.Page, vertical = Spacing.Md))
                        }
                        if (filtered) {
                            FilterSummary(picked.size, direction) {
                                accounts = emptySet()
                                direction = null
                            }
                        }
                        HorizontalDivider(Modifier.padding(horizontal = Spacing.Page), color = MaterialTheme.colorScheme.outlineVariant)
                        MoneyList(
                            shown = inAccounts.filter { direction == null || it.txn.direction == direction },
                            showAccount = picked.size != 1,
                            listState = listState,
                            onOpenEntry = onOpenEntry,
                            modifier = Modifier.weight(1f).fillMaxWidth(),
                        )
                    }
                }
            }
        }
    }
    if (filtering) {
        FilterSheet(
            choices = choices,
            picked = picked,
            direction = direction,
            onToggle = { key -> accounts = if (key in picked) picked - key else picked + key },
            onDirection = { direction = it },
            onClear = {
                accounts = emptySet()
                direction = null
            },
            onDismiss = { filtering = false },
        )
    }
}

/** An account that has transactions in the month shown: [newest] gives its name and logo. */
private class AccountChoice(val key: String, val newest: MoneyEntry, val count: Int)

private fun accountKey(entry: MoneyEntry) = "${entry.institution.id}|${entry.txn.instrument}|${entry.txn.accountTail}"

@Composable
private fun MonthBar(month: YearMonth, onMonthChange: (YearMonth) -> Unit) {
    val locale = rememberLocale()
    Row(Modifier.fillMaxWidth().padding(horizontal = Spacing.Sm, vertical = Spacing.Xs), verticalAlignment = Alignment.CenterVertically) {
        AppIconButton(
            onClick = { onMonthChange(month.minusMonths(1)) },
            icon = painterResource(R.drawable.ic_chevron_left),
            contentDescription = stringResource(R.string.money_previous_month),
        )
        Text(
            month.format(DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, "LLLLyyyy"))),
            style = MaterialTheme.typography.titleLargeEmphasized,
            modifier = Modifier.weight(1f),
        )
        AppIconButton(
            onClick = { onMonthChange(month.plusMonths(1)) },
            icon = painterResource(R.drawable.ic_chevron_right),
            contentDescription = stringResource(R.string.money_next_month),
            enabled = month < YearMonth.now(),
        )
    }
}

@Composable
private fun FilterSummary(accounts: Int, direction: Direction?, onClear: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(start = Spacing.Page, end = Spacing.Xs), verticalAlignment = Alignment.CenterVertically) {
        Text(
            listOfNotNull(
                if (accounts == 0) stringResource(R.string.money_all_accounts) else pluralStringResource(R.plurals.money_accounts_picked, accounts, accounts),
                direction?.let { stringResource(if (it == Direction.DEBIT) R.string.money_spent else R.string.money_received) },
            ).joinToString(" · "),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        TextButton(onClick = onClear, shapes = ButtonDefaults.shapes()) { Text(stringResource(R.string.money_filter_clear)) }
    }
}

@Composable
private fun MoneyList(
    shown: List<MoneyEntry>,
    showAccount: Boolean,
    listState: LazyListState,
    onOpenEntry: (MoneyEntry) -> Unit,
    modifier: Modifier = Modifier,
) {
    val days = remember(shown) { shown.groupBy { it.date.toLocalDate() }.toList() }
    val scope = rememberCoroutineScope()
    val scrolled by remember { derivedStateOf { listState.firstVisibleItemIndex > 2 } }
    Box(modifier) {
        LazyColumn(Modifier.fillMaxSize(), state = listState, contentPadding = PaddingValues(bottom = 96.dp)) {
            if (days.isEmpty()) {
                item {
                    Box(Modifier.fillParentMaxSize(), contentAlignment = Alignment.Center) {
                        EmptyState(
                            R.drawable.ic_inbox,
                            stringResource(R.string.money_empty_title),
                            stringResource(R.string.money_month_empty),
                        )
                    }
                }
            }
            days.forEach { (day, dayEntries) ->
                item(key = "day-$day") {
                    Text(
                        dayLabel(day),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = Spacing.Page, end = Spacing.Page, top = Spacing.Lg, bottom = Spacing.Xs),
                    )
                }
                items(dayEntries, key = { it.messageId }) {
                    Box(
                        Modifier.animateItem(
                            fadeInSpec = MaterialTheme.motionScheme.defaultEffectsSpec(),
                            placementSpec = MaterialTheme.motionScheme.defaultSpatialSpec(),
                            fadeOutSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
                        )
                    ) { MoneyRow(it, timeOnly = true, showAccount = showAccount, onClick = { onOpenEntry(it) }) }
                }
            }
            if (days.isNotEmpty()) {
                item {
                    Text(
                        stringResource(R.string.money_tap_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.fillMaxWidth().padding(Spacing.Page),
                    )
                }
            }
        }
        AnimatedVisibility(
            scrolled,
            Modifier.align(Alignment.BottomEnd).padding(Spacing.Lg),
            enter = fadeIn(MaterialTheme.motionScheme.fastEffectsSpec()) + scaleIn(MaterialTheme.motionScheme.fastSpatialSpec()),
            exit = fadeOut(MaterialTheme.motionScheme.fastEffectsSpec()) + scaleOut(MaterialTheme.motionScheme.fastSpatialSpec()),
        ) {
            SmallFloatingActionButton(onClick = { scope.launch { listState.animateScrollToItem(0) } }) {
                Icon(painterResource(R.drawable.ic_arrow_upward), contentDescription = stringResource(R.string.money_scroll_to_top))
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FilterSheet(
    choices: List<AccountChoice>,
    picked: Set<String>,
    direction: Direction?,
    onToggle: (String) -> Unit,
    onDirection: (Direction?) -> Unit,
    onClear: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        LazyColumn(contentPadding = PaddingValues(bottom = Spacing.Xl)) {
            item {
                Text(
                    stringResource(R.string.money_filter),
                    style = MaterialTheme.typography.titleLargeEmphasized,
                    modifier = Modifier.padding(horizontal = Spacing.Xl).semantics { heading() },
                )
            }
            item { SheetHeading(stringResource(R.string.money_filter_type)) }
            item {
                Box(Modifier.padding(horizontal = Spacing.Xl)) {
                    ConnectedChoiceRow(
                        options = listOf<Direction?>(null, Direction.DEBIT, Direction.CREDIT),
                        selected = direction,
                        onSelected = onDirection,
                    ) { value, checked ->
                        Text(
                            stringResource(
                                when (value) {
                                    null -> R.string.money_filter_all
                                    Direction.DEBIT -> R.string.money_spent
                                    Direction.CREDIT -> R.string.money_received
                                }
                            ),
                            style = if (checked) MaterialTheme.typography.labelLargeEmphasized else MaterialTheme.typography.labelLarge,
                            maxLines = 1,
                        )
                    }
                }
            }
            item { SheetHeading(stringResource(R.string.money_filter_accounts), stringResource(R.string.money_filter_accounts_hint)) }
            items(choices, key = { it.key }) { choice ->
                val name = choice.newest.institution.name
                Row(
                    Modifier
                        .fillMaxWidth()
                        .toggleable(value = choice.key in picked, role = Role.Checkbox, onValueChange = { onToggle(choice.key) })
                        .padding(horizontal = Spacing.Xl, vertical = Spacing.Sm),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Spacing.Lg),
                ) {
                    ContactAvatar(
                        label = name,
                        photoUri = choice.newest.logo,
                        size = 40.dp,
                        background = MaterialTheme.colorScheme.surfaceContainerHighest,
                        foreground = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Column(Modifier.weight(1f)) {
                        Text(accountLabel(choice.newest), style = MaterialTheme.typography.bodyLarge)
                        Text(
                            pluralStringResource(R.plurals.money_transactions, choice.count, choice.count),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Checkbox(checked = choice.key in picked, onCheckedChange = null)
                }
            }
            item {
                Row(Modifier.fillMaxWidth().padding(start = Spacing.Lg, end = Spacing.Xl, top = Spacing.Lg), verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = onClear, shapes = ButtonDefaults.shapes()) { Text(stringResource(R.string.money_filter_clear)) }
                    Box(Modifier.weight(1f))
                    Button(
                        onClick = { scope.launch { sheetState.hide() }.invokeOnCompletion { onDismiss() } },
                        shapes = ButtonDefaults.shapes(),
                    ) {
                        Text(stringResource(R.string.money_filter_done))
                    }
                }
            }
        }
    }
}

@Composable
private fun SheetHeading(text: String, hint: String? = null) {
    Column(Modifier.padding(start = Spacing.Xl, end = Spacing.Xl, top = Spacing.Xl, bottom = Spacing.Sm)) {
        Text(text, style = MaterialTheme.typography.titleMediumEmphasized, modifier = Modifier.semantics { heading() })
        hint?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
    }
}
