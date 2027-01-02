package com.cleanersms

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenu
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.toMutableStateMap
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.collapse
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.expand
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.cleanersms.ui.ConnectedChoiceRow
import com.cleanersms.ui.NewDot
import com.cleanersms.ui.adaptive.readableWidth
import com.cleanersms.ui.components.AppIconButton
import com.cleanersms.ui.components.BulletList
import com.cleanersms.ui.components.ScreenHeader
import com.cleanersms.ui.legal.LegalDocument
import com.cleanersms.ui.quickEffectsSpec
import com.cleanersms.ui.rememberReducedMotion
import com.cleanersms.ui.rowClickable
import com.cleanersms.ui.settings.BackupSection
import com.cleanersms.ui.snappyEffectsSpec
import com.cleanersms.ui.snappySpatialSpec
import com.cleanersms.ui.theme.CleanSmsTheme
import com.cleanersms.ui.theme.Spacing
import com.cleanersms.ui.useSlideTransitions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours

/** Settings' own screens, in the order the main one lists them. */
enum class SettingsSection(@param:StringRes val title: Int, @param:DrawableRes val icon: Int) {
    INBOX(R.string.settings_inbox, R.drawable.ic_inbox),
    NOTIFICATIONS(R.string.settings_notifications, R.drawable.ic_notifications),
    BACKUP(R.string.settings_backup, R.drawable.ic_backup_restore),
    ABOUT(R.string.settings_about, R.drawable.ic_info),
}

/** The list of settings sections, or one of them when opened with [intent]. */
class SettingsActivity : AppCompatActivity() {
    /** Goes up on every return here, to re-read what another settings screen may have changed. */
    internal var resumes by mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        useSlideTransitions()
        WhatsNew.load(this)
        showSettingsContent(SettingsSection.entries.find { it.name == intent.getStringExtra(EXTRA_SECTION) })
    }

    override fun onResume() {
        super.onResume()
        resumes++
    }

    companion object {
        private const val EXTRA_SECTION = "section"

        fun intent(context: Context, section: SettingsSection): Intent =
            Intent(context, SettingsActivity::class.java).putExtra(EXTRA_SECTION, section.name)
    }
}

private fun SettingsActivity.showSettingsContent(section: SettingsSection?) {
    setContent {
        var themeMode by remember(resumes) { mutableIntStateOf(AppSettings.getThemeMode(this)) }
        var promoNotificationsEnabled by remember(resumes) {
            mutableStateOf(AppSettings.getPromoNotificationsEnabled(this))
        }
        var groupSenders by remember(resumes) { mutableStateOf(AppSettings.getGroupSenders(this)) }
        var showSenderLogos by remember(resumes) { mutableStateOf(AppSettings.getShowSenderLogos(this)) }
        var deliveryReports by remember(resumes) { mutableStateOf(AppSettings.getDeliveryReportsEnabled(this)) }
        var otpAutoDeleteAfter by remember(resumes) { mutableStateOf(AppSettings.getOtpAutoDeleteAfter(this)) }
        val backgroundAllowed = BackgroundAccess.isAllowed(this)

        CleanSmsTheme {
            SettingsScreen(
                section = section,
                onOpenSection = { startActivity(SettingsActivity.intent(this, it)) },
                themeMode = themeMode,
                groupSenders = groupSenders,
                promoNotificationsEnabled = promoNotificationsEnabled,
                showSenderLogos = showSenderLogos,
                deliveryReports = deliveryReports,
                otpAutoDeleteAfter = otpAutoDeleteAfter,
                backgroundAllowed = backgroundAllowed,
                versionName = BuildConfig.VERSION_NAME,
                onBack = ::finish,
                onThemeSelected = { selected ->
                    themeMode = selected
                    AppSettings.setThemeMode(this, selected)
                    AppCompatDelegate.setDefaultNightMode(selected)
                },
                onGroupSendersChanged = { enabled ->
                    groupSenders = enabled
                    AppSettings.setGroupSenders(this, enabled)
                },
                onPromoNotificationsChanged = { enabled ->
                    promoNotificationsEnabled = enabled
                    AppSettings.setPromoNotificationsEnabled(this, enabled)
                },
                onShowSenderLogosChanged = { enabled ->
                    showSenderLogos = enabled
                    AppSettings.setShowSenderLogos(this, enabled)
                },
                onDeliveryReportsChanged = { enabled ->
                    deliveryReports = enabled
                    AppSettings.setDeliveryReportsEnabled(this, enabled)
                },
                countOtpsDeletedNow = { after, includeExisting ->
                    val on = AppSettings.getOtpAutoDeleteAfter(this).isPositive()
                    when {
                        on -> OtpCleanupReceiver.countDue(this, after, since = AppSettings.getOtpCleanupWatermark(this))
                        includeExisting -> OtpCleanupReceiver.countDue(this, after, since = 0L)
                        else -> 0
                    }
                },
                onOtpAutoDeleteSaved = { after, includeExisting ->
                    otpAutoDeleteAfter = after
                    AppSettings.setOtpAutoDeleteAfter(this, after, includeExisting)
                    OtpCleanupReceiver.request(this)
                },
                onOpenTrash = { startActivity(TrashActivity.intent(this)) },
                onOpenBlocked = { startActivity(BlockedActivity.intent(this)) },
                onOpenStats = { startActivity(Intent(this, StatsActivity::class.java)) },
                onAllowBackground = { BackgroundAccess.request(this) },
                )
            }
        }
}

object SettingsTestTags {
    const val GROUP_SENDERS = "settings_group_senders"
    const val PROMO_NOTIFICATIONS = "settings_promo_notifications"
    const val SENDER_LOGOS = "settings_sender_logos"
    fun section(section: SettingsSection) = "settings_section_${section.name}"
    const val DELIVERY_REPORTS = "settings_delivery_reports"
    const val OTP_AUTO_DELETE = "settings_otp_auto_delete"
    const val OTP_AUTO_DELETE_DIALOG = "settings_otp_auto_delete_dialog"
    const val OTP_AUTO_DELETE_SLIDER = "settings_otp_auto_delete_slider"
    const val OTP_AUTO_DELETE_EXISTING = "settings_otp_auto_delete_existing"
    const val TRASH = "settings_trash"
    const val BLOCKED = "settings_blocked"
    const val STATS = "settings_stats"
    const val BACKGROUND = "settings_background"
    const val TERMS = "settings_terms"
    const val PRIVACY = "settings_privacy"
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SettingsScreen(
    section: SettingsSection?,
    onOpenSection: (SettingsSection) -> Unit,
    themeMode: Int,
    groupSenders: Boolean,
    promoNotificationsEnabled: Boolean,
    showSenderLogos: Boolean,
    deliveryReports: Boolean,
    otpAutoDeleteAfter: Duration,
    backgroundAllowed: Boolean,
    versionName: String,
    onBack: () -> Unit,
    onThemeSelected: (Int) -> Unit,
    onGroupSendersChanged: (Boolean) -> Unit,
    onPromoNotificationsChanged: (Boolean) -> Unit,
    onShowSenderLogosChanged: (Boolean) -> Unit,
    onDeliveryReportsChanged: (Boolean) -> Unit,
    countOtpsDeletedNow: (after: Duration, includeExisting: Boolean) -> Int,
    onOtpAutoDeleteSaved: (after: Duration, includeExisting: Boolean) -> Unit,
    onOpenTrash: () -> Unit,
    onOpenBlocked: () -> Unit,
    onOpenStats: () -> Unit,
    onAllowBackground: () -> Unit,
) {
    Surface(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier.fillMaxSize().safeDrawingPadding(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            ScreenHeader(
                title = stringResource(section?.title ?: R.string.settings_title),
                onBack = onBack,
                actions = {
                    when (section) {
                        null -> WhatsNewButton(versionName)
                        SettingsSection.BACKUP -> SettingInfo(stringResource(R.string.settings_backup), stringArrayResource(R.array.settings_backup_info).toList())
                        else -> Unit
                    }
                },
            )
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .readableWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = Spacing.Page)
                    .padding(top = Spacing.Sm, bottom = Spacing.Xxl),
            ) {
                when (section) {
                    null -> {
                        val notificationsSummary = stringResource(
                            R.string.settings_summary_pair,
                            stringResource(
                                if (promoNotificationsEnabled) R.string.settings_summary_promotions_on
                                else R.string.settings_summary_promotions_off,
                            ),
                            stringResource(
                                if (deliveryReports) R.string.settings_summary_delivery_reports_on
                                else R.string.settings_summary_delivery_reports_off,
                            ),
                        )
                        SettingsLabel(stringResource(R.string.settings_group_app), topPadding = 0.dp)
                        ThemeSelector(themeMode, onThemeSelected)
                        Column(Modifier.padding(top = Spacing.Md)) {
                            SettingsGroup {
                                SettingsSwitchRow(
                                    title = stringResource(R.string.settings_sender_logos_title),
                                    subtitle = stringResource(R.string.settings_sender_logos_subtitle),
                                    checked = showSenderLogos,
                                    testTag = SettingsTestTags.SENDER_LOGOS,
                                    onCheckedChange = onShowSenderLogosChanged,
                                )
                            }
                        }
                        SettingsLabel(stringResource(R.string.settings_group_messages), topPadding = Spacing.Xl)
                        SettingsGroup {
                            SettingsSectionMenuRow(
                                entry = SettingsSection.INBOX,
                                summary = stringResource(R.string.settings_summary_opens_on, stringResource(R.string.tab_all)),
                                onClick = { onOpenSection(SettingsSection.INBOX) },
                            )
                            SettingsRowDivider()
                            SettingsSectionMenuRow(
                                entry = SettingsSection.NOTIFICATIONS,
                                summary = notificationsSummary,
                                onClick = { onOpenSection(SettingsSection.NOTIFICATIONS) },
                            )
                            SettingsRowDivider()
                            SettingsActivityMenuRow(
                                icon = R.drawable.ic_sync_alt,
                                title = stringResource(R.string.settings_background_title),
                                summary = stringResource(if (backgroundAllowed) R.string.settings_background_on else R.string.settings_background_off),
                                testTag = SettingsTestTags.BACKGROUND,
                                onClick = onAllowBackground,
                            )
                            SettingsRowDivider()
                            SettingsActivityMenuRow(
                                icon = R.drawable.ic_delete,
                                title = stringResource(R.string.trash_title),
                                summary = stringResource(R.string.exp_secondary_settings_summary_trash),
                                testTag = SettingsTestTags.TRASH,
                                onClick = onOpenTrash,
                            )
                            SettingsRowDivider()
                            SettingsActivityMenuRow(
                                icon = R.drawable.ic_block,
                                title = stringResource(R.string.blocked_title),
                                summary = stringResource(R.string.exp_secondary_settings_summary_blocked),
                                testTag = SettingsTestTags.BLOCKED,
                                onClick = onOpenBlocked,
                            )
                            SettingsRowDivider()
                            SettingsActivityMenuRow(
                                icon = R.drawable.ic_bar_chart,
                                title = stringResource(R.string.stats_title),
                                summary = stringResource(R.string.stats_private_note),
                                testTag = SettingsTestTags.STATS,
                                onClick = onOpenStats,
                            )
                        }
                        SettingsLabel(stringResource(R.string.settings_group_data), topPadding = Spacing.Xl)
                        SettingsGroup {
                            SettingsSectionMenuRow(
                                entry = SettingsSection.BACKUP,
                                summary = stringResource(R.string.settings_summary_backup),
                                onClick = { onOpenSection(SettingsSection.BACKUP) },
                            )
                        }
                        SettingsLabel(stringResource(R.string.settings_group_about), topPadding = Spacing.Xl)
                        SettingsGroup {
                            SettingsSectionMenuRow(
                                entry = SettingsSection.ABOUT,
                                summary = stringResource(R.string.settings_summary_version, versionName),
                                onClick = { onOpenSection(SettingsSection.ABOUT) },
                            )
                        }
                        Column(Modifier.padding(top = Spacing.Xl)) { DebugSettings.Content() }
                    }
                    SettingsSection.INBOX -> {
                        SettingsGroup {
                            SettingsSwitchRow(
                                title = stringResource(R.string.settings_group_senders_title),
                                subtitle = stringResource(R.string.settings_group_senders_subtitle),
                                checked = groupSenders,
                                testTag = SettingsTestTags.GROUP_SENDERS,
                                onCheckedChange = onGroupSendersChanged,
                                info = stringArrayResource(R.array.settings_group_senders_info).toList(),
                            )
                            SettingsRowDivider()
                            OtpAutoDeleteRow(otpAutoDeleteAfter, countOtpsDeletedNow, onOtpAutoDeleteSaved)
                        }
                    }
                    SettingsSection.NOTIFICATIONS -> {
                        SettingsGroup {
                            SettingsSwitchRow(
                                title = stringResource(R.string.settings_promo_notifications_title),
                                subtitle = stringResource(R.string.settings_promo_notifications_subtitle),
                                checked = promoNotificationsEnabled,
                                testTag = SettingsTestTags.PROMO_NOTIFICATIONS,
                                onCheckedChange = onPromoNotificationsChanged,
                            )
                            SettingsRowDivider()
                            SettingsSwitchRow(
                                title = stringResource(R.string.settings_delivery_reports_title),
                                subtitle = stringResource(R.string.settings_delivery_reports_subtitle),
                                checked = deliveryReports,
                                testTag = SettingsTestTags.DELIVERY_REPORTS,
                                onCheckedChange = onDeliveryReportsChanged,
                            )
                        }
                    }
                    SettingsSection.BACKUP -> Column(Modifier.padding(top = Spacing.Sm)) { BackupSection() }
                    SettingsSection.ABOUT -> {
                        val context = LocalContext.current
                        SettingsGroup {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(horizontal = Spacing.Lg, vertical = Spacing.Md),
                            ) {
                                Text(stringResource(R.string.settings_version), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                                Text(
                                    text = versionName,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    style = MaterialTheme.typography.labelLargeEmphasized,
                                )
                            }
                        }
                        SettingsDivider()
                        SettingsLink(stringResource(R.string.settings_terms), SettingsTestTags.TERMS) {
                            context.startActivity(LegalActivity.intent(context, LegalDocument.TERMS))
                        }
                        SettingsDivider()
                        SettingsLink(stringResource(R.string.settings_privacy), SettingsTestTags.PRIVACY) {
                            context.startActivity(LegalActivity.intent(context, LegalDocument.PRIVACY))
                        }
                        Text(
                            stringResource(R.string.settings_trademark_notice),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(top = Spacing.Lg),
                        )
                    }
                }
            }
        }
    }
}

/** A tonal surface that groups a section's rows: one calm container per group, never a card per row. */
@Composable
private fun SettingsGroup(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        content = { Column(content = content) },
    )
}

/** A hairline between rows of the same group, inset to the row's text column. */
@Composable
private fun SettingsRowDivider() {
    HorizontalDivider(
        color = MaterialTheme.colorScheme.outlineVariant,
        modifier = Modifier.padding(start = Spacing.Lg, end = Spacing.Lg),
    )
}

/** A row on the main settings screen: what it leads to, and how that's set now. */
@Composable
private fun SettingsMenuRow(@DrawableRes icon: Int, title: String, summary: String, modifier: Modifier) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.Md),
        modifier = Modifier.fillMaxWidth().then(modifier).heightIn(min = 64.dp).padding(horizontal = Spacing.Lg, vertical = Spacing.Sm),
    ) {
        Icon(painterResource(icon), contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(
                summary,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = Spacing.Xxs),
            )
        }
    }
}

@Composable
private fun SettingsSectionMenuRow(
    entry: SettingsSection,
    summary: String,
    onClick: () -> Unit,
) {
    val title = stringResource(entry.title)
    SettingsMenuRow(
        icon = entry.icon,
        title = title,
        summary = summary,
        modifier = Modifier
            .testTag(SettingsTestTags.section(entry))
            .rowClickable(
                onClick = onClick,
                onClickLabel = stringResource(R.string.settings_open_section, title),
            ),
    )
}

/** A row on the main settings screen that opens another screen of its own. */
@Composable
private fun SettingsActivityMenuRow(
    @DrawableRes icon: Int,
    title: String,
    summary: String,
    testTag: String,
    onClick: () -> Unit,
) {
    SettingsMenuRow(
        icon = icon,
        title = title,
        summary = summary,
        modifier = Modifier
            .testTag(testTag)
            .rowClickable(
                onClick = onClick,
                onClickLabel = stringResource(R.string.settings_open_section, title),
            ),
    )
}

/** Every version's notes, newest first, one open at a time or more: the installed version starts open (or the newest). */
@Composable
private fun Releases(currentVersion: String) {
    val resources = LocalContext.current.resources
    val releases = remember {
        resources.obtainTypedArray(R.array.whats_new).use { versions ->
            (0 until versions.length()).map { resources.getStringArray(versions.getResourceId(it, 0)) }
        }.filter { it.size > 1 } // the upcoming release stays out until it has notes
    }
    val open = remember {
        mutableStateListOf(releases.firstOrNull { it.first() == currentVersion }?.first() ?: releases.first().first())
    }
    val reducedMotion = rememberReducedMotion()
    val expandSpec = { if (reducedMotion) snap<IntSize>() else snappySpatialSpec<IntSize>() }
    val fadeInSpec = if (reducedMotion) snap<Float>() else snappyEffectsSpec()
    val fadeOutSpec = if (reducedMotion) snap<Float>() else quickEffectsSpec()
    Column(Modifier.verticalScroll(rememberScrollState())) {
        releases.forEachIndexed { index, release ->
            val version = release.first()
            val expanded = version in open
            val chevronTurn by animateFloatAsState(
                targetValue = if (expanded) 180f else 0f,
                animationSpec = if (reducedMotion) snap() else snappySpatialSpec(),
                label = "releaseChevron",
            )
            if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.Sm),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .rowClickable(onClick = { if (expanded) open.remove(version) else open.add(version) })
                    .semantics { if (expanded) collapse { open.remove(version) } else expand { open.add(version) } },
            ) {
                Text(version, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                if (version == currentVersion) {
                    Text(stringResource(R.string.whats_new_this_version), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                }
                Icon(
                    painterResource(R.drawable.ic_expand_more),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.rotate(chevronTurn),
                )
            }
            AnimatedVisibility(
                visible = expanded,
                enter = expandVertically(animationSpec = expandSpec()) + fadeIn(fadeInSpec),
                exit = shrinkVertically(animationSpec = expandSpec()) + fadeOut(fadeOutSpec),
            ) {
                BulletList(release.drop(1), Modifier.padding(bottom = Spacing.Lg))
            }
        }
    }
}

/** The header's What's new: this version's changes. Opening it clears the dots that led here after an update. */
@Composable
private fun WhatsNewButton(versionName: String) {
    val context = LocalContext.current
    var open by remember { mutableStateOf(false) }
    // A labelled action instead of an ambiguous glyph: the dot only flags that something is new.
    TextButton(
        onClick = {
            open = true
            WhatsNew.markSeen(context)
        },
        shapes = ButtonDefaults.shapes(),
        contentPadding = PaddingValues(horizontal = Spacing.Md, vertical = Spacing.Sm),
        modifier = Modifier.heightIn(min = 48.dp),
    ) {
        BadgedBox(badge = { if (WhatsNew.unseen) NewDot() }) {
            Text(stringResource(R.string.whats_new), style = MaterialTheme.typography.labelLarge)
        }
    }
    if (open) {
        AlertDialog(
            onDismissRequest = { open = false },
            title = { Text(stringResource(R.string.whats_new)) },
            text = { Releases(currentVersion = versionName.substringBefore('-')) },
            confirmButton = {
                TextButton(onClick = { open = false }, shapes = ButtonDefaults.shapes()) {
                    Text(stringResource(android.R.string.ok))
                }
            },
        )
    }
}

/** The ? in a screen's header or a setting's row, for explanations too long to show there: opens them in a dialog. */
@Composable
private fun SettingInfo(title: String, points: List<String>, modifier: Modifier = Modifier) {
    var open by remember { mutableStateOf(false) }
    AppIconButton(onClick = { open = true }, modifier = modifier) {
        Icon(
            painterResource(R.drawable.ic_help_filled),
            contentDescription = stringResource(R.string.settings_help, title),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp),
        )
    }
    if (open) {
        AlertDialog(
            onDismissRequest = { open = false },
            title = { Text(title) },
            text = { BulletList(points) },
            confirmButton = {
                TextButton(onClick = { open = false }, shapes = ButtonDefaults.shapes()) {
                    Text(stringResource(android.R.string.ok))
                }
            },
        )
    }
}

@Composable
private fun SettingsLabel(text: String, topPadding: androidx.compose.ui.unit.Dp) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLargeEmphasized,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = topPadding, bottom = Spacing.Sm),
    )
}

private data class ThemeOption(
    val mode: Int,
    @param:StringRes val label: Int,
    @param:DrawableRes val icon: Int,
)

private val themeOptions = listOf(
    ThemeOption(AppSettings.THEME_LIGHT, R.string.settings_theme_light, R.drawable.ic_sun),
    ThemeOption(AppSettings.THEME_DARK, R.string.settings_theme_dark, R.drawable.ic_moon),
    ThemeOption(AppSettings.THEME_SYSTEM, R.string.settings_theme_system, R.drawable.ic_brightness_auto),
)

@Composable
private fun ThemeSelector(selectedMode: Int, onSelected: (Int) -> Unit) {
    ConnectedChoiceRow(themeOptions, themeOptions.first { it.mode == selectedMode }, { onSelected(it.mode) }) { option, _ ->
        Icon(painterResource(option.icon), contentDescription = null, modifier = Modifier.size(ToggleButtonDefaults.IconSize))
        Spacer(Modifier.size(ToggleButtonDefaults.IconSpacing))
        Text(stringResource(option.label), maxLines = 1)
    }
}

/** Slider stops: short enough for one-off codes, long enough to look one up again. */
private val OTP_KEEP_STOPS = listOf(12.hours, 1.days, 7.days, 30.days)

@Composable
private fun OtpAutoDeleteRow(
    after: Duration,
    countDeletedNow: (after: Duration, includeExisting: Boolean) -> Int,
    onSave: (after: Duration, includeExisting: Boolean) -> Unit,
) {
    var editing by remember { mutableStateOf(false) }
    val reducedMotion = rememberReducedMotion()
    val colorSpec = if (reducedMotion) snap<Color>() else quickEffectsSpec()
    val chipContainer by animateColorAsState(
        targetValue = if (after.isPositive()) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerHighest,
        animationSpec = colorSpec,
        label = "otpChipContainer",
    )
    val chipContent by animateColorAsState(
        targetValue = if (after.isPositive()) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
        animationSpec = colorSpec,
        label = "otpChipContent",
    )
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .testTag(SettingsTestTags.OTP_AUTO_DELETE)
            .rowClickable(
                onClick = { editing = true },
                onClickLabel = stringResource(R.string.settings_otp_auto_delete_change),
            )
            .heightIn(min = 64.dp)
            .padding(horizontal = Spacing.Lg, vertical = Spacing.Sm),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(stringResource(R.string.settings_otp_auto_delete_title), style = MaterialTheme.typography.titleMedium)
            Text(
                text = stringResource(R.string.settings_otp_auto_delete_subtitle),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(top = Spacing.Xxs),
            )
        }
        Surface(
            shape = MaterialTheme.shapes.small,
            color = chipContainer,
            modifier = Modifier.padding(start = Spacing.Sm),
        ) {
            Text(
                text = if (after.isPositive()) stringResource(R.string.settings_otp_auto_delete_after, durationLabel(after))
                else stringResource(R.string.settings_otp_auto_delete_never),
                color = chipContent,
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.padding(horizontal = Spacing.Md, vertical = Spacing.Xs),
            )
        }
    }
    if (editing) {
        OtpAutoDeleteDialog(
            current = after,
            countDeletedNow = countDeletedNow,
            onSave = { newAfter, includeExisting -> onSave(newAfter, includeExisting); editing = false },
            onDismiss = { editing = false },
        )
    }
}

@Composable
private fun OtpAutoDeleteDialog(
    current: Duration,
    countDeletedNow: (after: Duration, includeExisting: Boolean) -> Int,
    onSave: (after: Duration, includeExisting: Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    val isOn = current.isPositive()
    var stop by remember {
        mutableIntStateOf(if (isOn) OTP_KEEP_STOPS.indexOfFirst { it >= current }.takeIf { it >= 0 } ?: OTP_KEEP_STOPS.lastIndex
        else OTP_KEEP_STOPS.indexOf(1.days))
    }
    // Turning it on asks whether OTPs already on the phone count too; changing it later keeps that choice.
    var includeExisting by remember { mutableStateOf(false) }
    val after = OTP_KEEP_STOPS[stop]
    val deletedNow by produceState<Int?>(null, after, includeExisting) {
        value = null
        value = withContext(Dispatchers.IO) { countDeletedNow(after, includeExisting) }
    }
    val afterLabel = durationLabel(after)
    AlertDialog(
        modifier = Modifier.testTag(SettingsTestTags.OTP_AUTO_DELETE_DIALOG),
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.settings_otp_auto_delete_title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(
                    stringResource(R.string.settings_otp_auto_delete_after, afterLabel),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
                Column(
                    modifier = Modifier
                        .padding(top = Spacing.Sm)
                        .testTag(SettingsTestTags.OTP_AUTO_DELETE_SLIDER),
                ) {
                    OTP_KEEP_STOPS.forEachIndexed { index, option ->
                        ScopeOption(
                            selected = index == stop,
                            title = durationLabel(option),
                            onClick = { stop = index },
                        )
                    }
                }
                if (!isOn) {
                    Text(
                        stringResource(R.string.settings_otp_auto_delete_scope),
                        style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.padding(top = Spacing.Lg, bottom = Spacing.Xs),
                    )
                    ScopeOption(
                        selected = !includeExisting,
                        title = stringResource(R.string.settings_otp_auto_delete_new_only),
                        detail = stringResource(R.string.settings_otp_auto_delete_new_only_detail),
                        onClick = { includeExisting = false },
                    )
                    ScopeOption(
                        selected = includeExisting,
                        title = stringResource(R.string.settings_otp_auto_delete_existing),
                        detail = deletedNowText(deletedNow, afterLabel, explainNone = true),
                        testTag = SettingsTestTags.OTP_AUTO_DELETE_EXISTING,
                        onClick = { includeExisting = true },
                    )
                } else {
                    deletedNow?.takeIf { it > 0 }?.let {
                        Text(
                            deletedNowText(it, afterLabel, explainNone = false),
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(top = Spacing.Lg),
                        )
                    }
                }
                Text(
                    stringResource(R.string.settings_otp_auto_delete_subtitle),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(top = Spacing.Lg),
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onSave(after, includeExisting) },
                shapes = ButtonDefaults.shapes(),
            ) {
                Text(stringResource(if (isOn) R.string.settings_otp_auto_delete_save else R.string.settings_otp_auto_delete_confirm))
            }
        },
        dismissButton = {
            Row {
                if (isOn) {
                    TextButton(
                        onClick = { onSave(Duration.ZERO, false) },
                        shapes = ButtonDefaults.shapes(),
                    ) { Text(stringResource(R.string.settings_otp_auto_delete_turn_off)) }
                }
                TextButton(onClick = onDismiss, shapes = ButtonDefaults.shapes()) {
                    Text(stringResource(R.string.dialog_delete_negative))
                }
            }
        },
    )
}

@Composable
private fun ScopeOption(
    selected: Boolean,
    title: String,
    detail: String? = null,
    onClick: () -> Unit,
    testTag: String = "",
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .testTag(testTag)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .heightIn(min = 48.dp)
            .padding(vertical = Spacing.Xs),
    ) {
        RadioButton(selected = selected, onClick = null)
        Column(modifier = Modifier.padding(start = Spacing.Md)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (detail != null) {
                Text(detail, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
private fun deletedNowText(count: Int?, afterLabel: String, explainNone: Boolean): String = when {
    count == null -> stringResource(R.string.settings_otp_auto_delete_counting)
    count == 0 && explainNone -> stringResource(R.string.settings_otp_auto_delete_none_now, afterLabel)
    else -> pluralStringResource(R.plurals.settings_otp_auto_delete_deleted_now, count, count, afterLabel)
}

@Composable
private fun durationLabel(duration: Duration): String {
    val days = duration.inWholeDays.toInt()
    val hours = duration.inWholeHours.toInt()
    return when {
        // The default keep time reads clearly as a day's worth of hours
        duration == 1.days -> pluralStringResource(R.plurals.duration_hours, 24, 24)
        days >= 1 && duration == days.days -> pluralStringResource(R.plurals.duration_days, days, days)
        else -> pluralStringResource(R.plurals.duration_hours, hours, hours)
    }
}

@Composable
@OptIn(ExperimentalMaterial3Api::class)
private fun <T> SettingsDropdownRow(
    title: String,
    subtitle: String?,
    selectedLabel: String,
    options: List<Pair<T, String>>,
    testTag: String,
    onSelected: (T) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .padding(horizontal = Spacing.Lg, vertical = Spacing.Sm),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(top = Spacing.Xxs),
                )
            }
        }
        ExposedDropdownMenuBox(
            expanded = expanded,
            onExpandedChange = { expanded = it },
        ) {
            TextButton(
                onClick = { expanded = true },
                shapes = ButtonDefaults.shapes(),
                colors = ButtonDefaults.filledTonalButtonColors(),
                modifier = Modifier
                    .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
                    .testTag(testTag)
                    .heightIn(min = 48.dp),
            ) {
                Text(selectedLabel)
                Icon(
                    painter = painterResource(R.drawable.ic_arrow_drop_down),
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
            }
            ExposedDropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false },
                modifier = Modifier.width(168.dp),
            ) {
                options.forEach { (value, label) ->
                    DropdownMenuItem(
                        text = { Text(label) },
                        onClick = {
                            onSelected(value)
                            expanded = false
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingsSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    testTag: String,
    onCheckedChange: (Boolean) -> Unit,
    info: List<String>? = null,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .testTag(testTag)
            .toggleable(
                value = checked,
                role = Role.Switch,
                onValueChange = onCheckedChange,
            )
            .heightIn(min = 64.dp)
            .padding(horizontal = Spacing.Lg, vertical = Spacing.Sm),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(
                text = subtitle,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 2, // anything longer belongs behind the ?
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = Spacing.Xxs),
            )
        }
        if (info != null) SettingInfo(title, info)
        Switch(
            checked = checked,
            onCheckedChange = null,
            modifier = Modifier.padding(start = if (info != null) Spacing.Xs else Spacing.Md),
        )
    }
}

@Composable
private fun SettingsDivider() {
    HorizontalDivider(
        color = MaterialTheme.colorScheme.outlineVariant,
        modifier = Modifier.padding(vertical = Spacing.Xs),
    )
}

@Composable
private fun SettingsLink(text: String, testTag: String, onClick: () -> Unit) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleMedium,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .testTag(testTag)
            .rowClickable(onClick = onClick)
            .padding(vertical = Spacing.Lg),
    )
}


