package com.praveenpuglia.cleansms

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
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
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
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
import androidx.compose.ui.text.font.FontFamily as ComposeFontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import com.praveenpuglia.cleansms.ui.ConnectedChoiceRow
import com.praveenpuglia.cleansms.ui.NewDot
import com.praveenpuglia.cleansms.ui.WithBackgroundAccessBanner
import com.praveenpuglia.cleansms.ui.adaptive.readableWidth
import com.praveenpuglia.cleansms.ui.components.AppIconButton
import com.praveenpuglia.cleansms.ui.components.BulletList
import com.praveenpuglia.cleansms.ui.components.ScreenHeader
import com.praveenpuglia.cleansms.ui.rowClickable
import com.praveenpuglia.cleansms.ui.settings.BackupSection
import com.praveenpuglia.cleansms.ui.theme.CleanSmsTheme
import com.praveenpuglia.cleansms.ui.theme.GoogleSansCode
import com.praveenpuglia.cleansms.ui.theme.GoogleSansFlex
import com.praveenpuglia.cleansms.ui.theme.Spacing
import com.praveenpuglia.cleansms.ui.useSlideTransitions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours

/** Settings' own screens, in the order the main one lists them. */
enum class SettingsSection(@param:StringRes val title: Int, @param:DrawableRes val icon: Int) {
    APPEARANCE(R.string.settings_appearance, R.drawable.ic_palette),
    INBOX(R.string.settings_inbox, R.drawable.ic_inbox),
    NOTIFICATIONS(R.string.settings_notifications, R.drawable.ic_notifications),
    EXPERIMENTAL(R.string.highlights_experimental, R.drawable.ic_science),
    BACKUP(R.string.settings_backup, R.drawable.ic_backup_restore),
    ABOUT(R.string.settings_about, R.drawable.ic_info),
}

/** The list of settings sections, or one of them when opened with [intent]. */
class SettingsActivity : AppCompatActivity() {
    /** Goes up on every return here, to re-read what another settings screen may have changed. */
    internal var resumes by mutableIntStateOf(0)
    private var appliedFont: AppSettings.FontFamily? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        FontThemeHelper.apply(this)
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        useSlideTransitions()
        WhatsNew.load(this)
        appliedFont = AppSettings.getFontFamily(this)
        showSettingsContent(SettingsSection.entries.find { it.name == intent.getStringExtra(EXTRA_SECTION) })
    }

    override fun onResume() {
        super.onResume()
        if (AppSettings.getFontFamily(this) != appliedFont) recreate() else resumes++
    }

    internal fun openUrl(url: String) {
        try {
            startActivity(Intent(Intent.ACTION_VIEW, url.toUri()))
        } catch (_: ActivityNotFoundException) {
            // A browser is not guaranteed on managed or test devices.
        }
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
        var fontFamily by remember(resumes) { mutableStateOf(AppSettings.getFontFamily(this)) }
        var defaultTab by remember(resumes) { mutableStateOf(AppSettings.getDefaultTab(this)) }
        var allTabEnabled by remember(resumes) { mutableStateOf(AppSettings.getAllTabEnabled(this)) }
        var promoNotificationsEnabled by remember(resumes) {
            mutableStateOf(AppSettings.getPromoNotificationsEnabled(this))
        }
        var groupSenders by remember(resumes) { mutableStateOf(AppSettings.getGroupSenders(this)) }
        var showSenderLogos by remember(resumes) { mutableStateOf(AppSettings.getShowSenderLogos(this)) }
        var deliveryReports by remember(resumes) { mutableStateOf(AppSettings.getDeliveryReportsEnabled(this)) }
        val features = remember(resumes) {
            ExperimentalFeature.entries.map { it to AppSettings.isFeatureEnabled(this, it) }.toMutableStateMap()
        }
        var otpAutoDeleteAfter by remember(resumes) { mutableStateOf(AppSettings.getOtpAutoDeleteAfter(this)) }

        CleanSmsTheme {
            WithBackgroundAccessBanner {
                SettingsScreen(
                    section = section,
                    onOpenSection = { startActivity(SettingsActivity.intent(this, it)) },
                    themeMode = themeMode,
                    fontFamily = fontFamily,
                    defaultTab = defaultTab,
                    allTabEnabled = allTabEnabled,
                    groupSenders = groupSenders,
                    promoNotificationsEnabled = promoNotificationsEnabled,
                    showSenderLogos = showSenderLogos,
                    deliveryReports = deliveryReports,
                    otpAutoDeleteAfter = otpAutoDeleteAfter,
                    features = features,
                    versionName = BuildConfig.VERSION_NAME,
                    onBack = ::finish,
                    onThemeSelected = { selected ->
                        themeMode = selected
                        AppSettings.setThemeMode(this, selected)
                        AppCompatDelegate.setDefaultNightMode(selected)
                    },
                    onFontSelected = { selected ->
                        if (selected != fontFamily) {
                            fontFamily = selected
                            AppSettings.setFontFamily(this, selected)
                            recreate()
                        }
                    },
                    onDefaultTabSelected = { selected ->
                        defaultTab = selected
                        AppSettings.setDefaultTab(this, selected)
                    },
                    onAllTabChanged = { enabled ->
                        allTabEnabled = enabled
                        AppSettings.setAllTabEnabled(this, enabled)
                        if (!enabled && defaultTab == AppSettings.DefaultTab.ALL) {
                            defaultTab = AppSettings.DefaultTab.OTP
                            AppSettings.setDefaultTab(this, AppSettings.DefaultTab.OTP)
                        }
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
                    onFeatureChanged = { feature, enabled ->
                        features[feature] = enabled
                        AppSettings.setFeatureEnabled(this, feature, enabled)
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
                    onTermsClick = { openUrl("https://clean-sms.praveenpuglia.com/tnc") },
                    onPrivacyClick = { openUrl("https://clean-sms.praveenpuglia.com/privacy-policy") },
                    onOpenTrash = { startActivity(TrashActivity.intent(this)) },
                    onOpenBlocked = { startActivity(BlockedActivity.intent(this)) },
                    onOpenStats = { startActivity(Intent(this, StatsActivity::class.java)) },
                )
            }
        }
    }
}

object SettingsTestTags {
    const val DEFAULT_TAB = "settings_default_tab"
    const val ALL_TAB = "settings_all_tab"
    const val GROUP_SENDERS = "settings_group_senders"
    const val PROMO_NOTIFICATIONS = "settings_promo_notifications"
    const val SENDER_LOGOS = "settings_sender_logos"
    fun section(section: SettingsSection) = "settings_section_${section.name}"
    fun feature(feature: ExperimentalFeature) = "settings_feature_${feature.key}"
    const val DELIVERY_REPORTS = "settings_delivery_reports"
    const val OTP_AUTO_DELETE = "settings_otp_auto_delete"
    const val OTP_AUTO_DELETE_DIALOG = "settings_otp_auto_delete_dialog"
    const val OTP_AUTO_DELETE_SLIDER = "settings_otp_auto_delete_slider"
    const val OTP_AUTO_DELETE_EXISTING = "settings_otp_auto_delete_existing"
    const val TRASH = "settings_trash"
    const val BLOCKED = "settings_blocked"
    const val STATS = "settings_stats"
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SettingsScreen(
    section: SettingsSection?,
    onOpenSection: (SettingsSection) -> Unit,
    themeMode: Int,
    fontFamily: AppSettings.FontFamily,
    defaultTab: AppSettings.DefaultTab,
    allTabEnabled: Boolean,
    groupSenders: Boolean,
    promoNotificationsEnabled: Boolean,
    showSenderLogos: Boolean,
    deliveryReports: Boolean,
    otpAutoDeleteAfter: Duration,
    features: Map<ExperimentalFeature, Boolean>,
    versionName: String,
    onBack: () -> Unit,
    onThemeSelected: (Int) -> Unit,
    onFontSelected: (AppSettings.FontFamily) -> Unit,
    onDefaultTabSelected: (AppSettings.DefaultTab) -> Unit,
    onAllTabChanged: (Boolean) -> Unit,
    onGroupSendersChanged: (Boolean) -> Unit,
    onPromoNotificationsChanged: (Boolean) -> Unit,
    onShowSenderLogosChanged: (Boolean) -> Unit,
    onDeliveryReportsChanged: (Boolean) -> Unit,
    onFeatureChanged: (ExperimentalFeature, Boolean) -> Unit,
    countOtpsDeletedNow: (after: Duration, includeExisting: Boolean) -> Int,
    onOtpAutoDeleteSaved: (after: Duration, includeExisting: Boolean) -> Unit,
    onTermsClick: () -> Unit,
    onPrivacyClick: () -> Unit,
    onOpenTrash: () -> Unit,
    onOpenBlocked: () -> Unit,
    onOpenStats: () -> Unit,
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
                        val appearanceSummary = stringResource(
                            if (showSenderLogos) R.string.settings_summary_appearance_on else R.string.settings_summary_appearance_off,
                            stringResource(themeOptions.first { it.mode == themeMode }.label),
                        )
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
                        SettingsGroup {
                            SettingsSectionMenuRow(
                                entry = SettingsSection.APPEARANCE,
                                summary = appearanceSummary,
                                onClick = { onOpenSection(SettingsSection.APPEARANCE) },
                            )
                        }
                        SettingsLabel(stringResource(R.string.settings_group_messages), topPadding = Spacing.Xl)
                        SettingsGroup {
                            SettingsSectionMenuRow(
                                entry = SettingsSection.INBOX,
                                summary = stringResource(R.string.settings_summary_opens_on, stringResource(defaultTab.labelResource())),
                                onClick = { onOpenSection(SettingsSection.INBOX) },
                            )
                            SettingsRowDivider()
                            SettingsSectionMenuRow(
                                entry = SettingsSection.NOTIFICATIONS,
                                summary = notificationsSummary,
                                onClick = { onOpenSection(SettingsSection.NOTIFICATIONS) },
                            )
                            SettingsRowDivider()
                            SettingsSectionMenuRow(
                                entry = SettingsSection.EXPERIMENTAL,
                                summary = stringResource(
                                    if (features[ExperimentalFeature.HIGHLIGHTS] == true) R.string.settings_summary_highlights_on
                                    else R.string.settings_summary_highlights_off,
                                ),
                                onClick = { onOpenSection(SettingsSection.EXPERIMENTAL) },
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
                        SettingsLabel(stringResource(R.string.settings_group_support), topPadding = Spacing.Xl)
                        SettingsGroup { DonateRow() }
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
                    SettingsSection.APPEARANCE -> {
                        SettingsLabel(stringResource(R.string.settings_theme_label), topPadding = Spacing.Sm)
                        ThemeSelector(themeMode, onThemeSelected)
                        SettingsLabel(stringResource(R.string.settings_font_label), topPadding = Spacing.Lg)
                        FontSelector(fontFamily, onFontSelected)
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
                    SettingsSection.INBOX -> {
                        SettingsGroup {
                            DefaultTabRow(defaultTab, allTabEnabled, onDefaultTabSelected)
                            SettingsRowDivider()
                            SettingsSwitchRow(
                                title = stringResource(R.string.settings_all_tab_title),
                                subtitle = stringResource(R.string.settings_all_tab_subtitle),
                                checked = allTabEnabled,
                                testTag = SettingsTestTags.ALL_TAB,
                                onCheckedChange = onAllTabChanged,
                            )
                            SettingsRowDivider()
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
                    SettingsSection.EXPERIMENTAL -> SettingsGroup {
                        ExperimentalFeature.entries.forEachIndexed { index, feature ->
                            if (index > 0) SettingsRowDivider()
                            SettingsSwitchRow(
                                title = stringResource(feature.title),
                                subtitle = stringResource(feature.description),
                                checked = features.getValue(feature),
                                testTag = SettingsTestTags.feature(feature),
                                onCheckedChange = { onFeatureChanged(feature, it) },
                            )
                        }
                    }
                    SettingsSection.BACKUP -> Column(Modifier.padding(top = Spacing.Sm)) { BackupSection() }
                    SettingsSection.ABOUT -> {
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
                        SettingsLink(stringResource(R.string.settings_terms), onTermsClick)
                        SettingsDivider()
                        SettingsLink(stringResource(R.string.settings_privacy), onPrivacyClick)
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
    Column(Modifier.verticalScroll(rememberScrollState())) {
        releases.forEachIndexed { index, release ->
            val version = release.first()
            val expanded = version in open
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
                    modifier = Modifier.rotate(if (expanded) 180f else 0f),
                )
            }
            AnimatedVisibility(
                visible = expanded,
                enter = expandVertically(animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec<IntSize>()),
                exit = shrinkVertically(animationSpec = MaterialTheme.motionScheme.fastSpatialSpec<IntSize>()),
            ) {
                BulletList(release.drop(1), Modifier.padding(bottom = Spacing.Lg))
            }
        }
    }
}

private const val UPI_ID = "cleansms@axl"

/**
 * Support Clean SMS: a tap shows a UPI QR code and the UPI ID to copy; a long press copies the ID directly.
 * UPI apps block upi://pay links opened from other apps for person-to-person payments, but they accept the
 * same link from a scanned QR code (a screenshot picked in their scanner works on this phone) or a pasted ID.
 */
@Composable
private fun DonateRow() {
    val context = LocalContext.current
    var showQr by remember { mutableStateOf(false) }
    // Android 13+ shows its own "copied" confirmation, so there's no toast
    fun copyId() {
        context.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText("UPI ID", UPI_ID))
    }
    SettingsMenuRow(
        icon = R.drawable.ic_favorite,
        title = stringResource(R.string.settings_donate_title),
        summary = stringResource(R.string.settings_donate_subtitle, UPI_ID),
        modifier = Modifier.rowClickable(
            onClick = { showQr = true },
            onClickLabel = stringResource(R.string.settings_donate_action),
            onLongClick = ::copyId,
        ),
    )
    if (showQr) {
        AlertDialog(
            onDismissRequest = { showQr = false },
            title = { Text(stringResource(R.string.settings_donate_title)) },
            text = {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Spacing.Lg)) {
                    // Fixed black on white in both themes: scanners need the contrast
                    Image(
                        painterResource(R.drawable.upi_qr),
                        contentDescription = stringResource(R.string.settings_donate_qr_description, UPI_ID),
                        modifier = Modifier.size(220.dp).clip(MaterialTheme.shapes.medium),
                    )
                    Text(stringResource(R.string.settings_donate_qr_hint, UPI_ID), style = MaterialTheme.typography.bodyMedium)
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        copyId()
                        showQr = false
                    },
                    shapes = ButtonDefaults.shapes(),
                ) { Text(stringResource(R.string.settings_donate_copy)) }
            },
            dismissButton = {
                TextButton(onClick = { showQr = false }, shapes = ButtonDefaults.shapes()) {
                    Text(stringResource(R.string.settings_donate_close))
                }
            },
        )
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

@Composable
private fun FontSelector(
    selectedFont: AppSettings.FontFamily,
    onSelected: (AppSettings.FontFamily) -> Unit,
) {
    val labels = AppSettings.FontFamily.entries.associateWith { stringResource(it.labelResource()) }
    ConnectedChoiceRow(
        options = AppSettings.FontFamily.entries,
        selected = selectedFont,
        onSelected = onSelected,
        itemModifier = { font ->
            Modifier.semantics { contentDescription = labels.getValue(font) }
        },
    ) { font, _ ->
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(Spacing.Xxs),
        ) {
            Text(
                text = stringResource(R.string.settings_font_sample),
                fontFamily = when (font) {
                    AppSettings.FontFamily.SANS_SERIF -> GoogleSansFlex
                    AppSettings.FontFamily.MONOSPACE -> GoogleSansCode
                    AppSettings.FontFamily.SYSTEM -> ComposeFontFamily.SansSerif
                },
                maxLines = 1,
            )
            Text(
                text = labels.getValue(font),
                style = MaterialTheme.typography.labelSmall,
                maxLines = 1,
            )
        }
    }
    Spacer(Modifier.height(Spacing.Sm))
}

@Composable
private fun DefaultTabRow(
    selectedTab: AppSettings.DefaultTab,
    allTabEnabled: Boolean,
    onSelected: (AppSettings.DefaultTab) -> Unit,
) {
    SettingsDropdownRow(
        title = stringResource(R.string.settings_default_tab),
        subtitle = null,
        selectedLabel = stringResource(selectedTab.labelResource()),
        options = (listOf(AppSettings.DefaultTab.ALL) + AppSettings.DefaultTab.entries.filterNot { it == AppSettings.DefaultTab.ALL })
            .filter { it != AppSettings.DefaultTab.ALL || allTabEnabled }
            .map { it to stringResource(it.labelResource()) },
        testTag = SettingsTestTags.DEFAULT_TAB,
        onSelected = onSelected,
    )
}

/** Slider stops: short enough for one-off codes, long enough to look one up again. */
private val OTP_KEEP_STOPS = listOf(1.hours, 2.hours, 3.hours, 6.hours, 12.hours, 1.days, 2.days, 3.days, 5.days, 7.days, 14.days, 30.days)

@Composable
private fun OtpAutoDeleteRow(
    after: Duration,
    countDeletedNow: (after: Duration, includeExisting: Boolean) -> Int,
    onSave: (after: Duration, includeExisting: Boolean) -> Unit,
) {
    var editing by remember { mutableStateOf(false) }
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
            color = if (after.isPositive()) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerHighest,
            modifier = Modifier.padding(start = Spacing.Sm),
        ) {
            Text(
                text = if (after.isPositive()) stringResource(R.string.settings_otp_auto_delete_after, durationLabel(after))
                else stringResource(R.string.settings_otp_auto_delete_never),
                color = if (after.isPositive()) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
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
    return if (days >= 1 && duration == days.days) pluralStringResource(R.plurals.duration_days, days, days)
    else pluralStringResource(R.plurals.duration_hours, hours, hours)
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
private fun SettingsLink(text: String, onClick: () -> Unit) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleMedium,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .rowClickable(onClick = onClick)
            .padding(vertical = Spacing.Lg),
    )
}

@StringRes
private fun AppSettings.DefaultTab.labelResource(): Int = when (this) {
    AppSettings.DefaultTab.ALL -> R.string.tab_all
    AppSettings.DefaultTab.OTP -> R.string.tab_otp
    AppSettings.DefaultTab.PERSONAL -> R.string.category_personal
    AppSettings.DefaultTab.TRANSACTIONAL -> R.string.category_transactions
    AppSettings.DefaultTab.SERVICE -> R.string.category_service
    AppSettings.DefaultTab.PROMOTIONAL -> R.string.category_promotions
    AppSettings.DefaultTab.GOVERNMENT -> R.string.category_government
}

@StringRes
private fun AppSettings.FontFamily.labelResource(): Int = when (this) {
    AppSettings.FontFamily.SANS_SERIF -> R.string.settings_font_sans_serif
    AppSettings.FontFamily.MONOSPACE -> R.string.settings_font_monospace
    AppSettings.FontFamily.SYSTEM -> R.string.settings_font_system
}

