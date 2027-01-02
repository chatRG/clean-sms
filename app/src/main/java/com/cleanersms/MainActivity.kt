package com.cleanersms

import android.Manifest
import androidx.core.net.toUri
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.pm.PackageManager
import android.content.ActivityNotFoundException
import android.content.Intent
import android.provider.Telephony
import android.app.role.RoleManager
import android.database.ContentObserver
import android.net.Uri
import android.os.Bundle
import android.util.Log
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import android.provider.ContactsContract
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.snap
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.unit.dp
import com.cleanersms.reminders.RemindersViewModel
import com.cleanersms.ui.MainNavigationRail
import com.cleanersms.ui.MainTab
import com.cleanersms.ui.ScrollHideState
import com.cleanersms.ui.adaptive.WindowWidth
import com.cleanersms.ui.adaptive.rememberWindowWidth
import com.cleanersms.ui.pageEffectsSpec
import com.cleanersms.ui.quickEffectsSpec
import com.cleanersms.ui.rememberReducedMotion
import com.cleanersms.ui.rememberScrollHideState
import com.cleanersms.ui.reminders.RemindersScreen
import com.cleanersms.ui.revealHiddenBarOnTap
import com.cleanersms.ui.snappyEffectsSpec
import com.cleanersms.ui.inbox.InboxScreen
import com.cleanersms.ui.onboarding.OnboardingScreen
import com.cleanersms.ui.onboarding.OnboardingUiState
import com.cleanersms.ui.search.AnimatedBottomSearchBar
import com.cleanersms.ui.search.SearchMorphBottomBar
import com.cleanersms.ui.theme.CleanSmsTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : AppCompatActivity() {
    private val observerHandler = android.os.Handler(android.os.Looper.getMainLooper())
    private val inbox: InboxViewModel by viewModels()
    private val reminders: RemindersViewModel by viewModels()
    private val snackbarHostState = SnackbarHostState()
    private var mainTab by mutableStateOf(MainTab.MESSAGES)
    /** True between onResume and onPause, so provider changes found while covered are applied on return. */
    private var isForeground = false
    /** SMS changed while this screen was covered (another screen, another app): reload once on return. */
    private var smsDirty = false
    /** Reminders changed while another tab was showing (or while covered), so reload once on return. */
    private var remindersDirty = false
    private var observerReloadScheduled = false
    private var lastShowSenderLogos = true
    private var lastGroupSenders = false
    private val reloadFromObserver = Runnable {
        observerReloadScheduled = false
        if (!isForeground) {
            smsDirty = true
            return@Runnable
        }
        inbox.reload()
        if (mainTab == MainTab.REMINDERS) {
            reminders.reload()
            remindersDirty = false
        } else {
            remindersDirty = true
        }
    }
    // Reload while visible when SMS change (incoming, other apps, our own writes); debounced.
    private val smsObserver = object : ContentObserver(observerHandler) {
        override fun onChange(selfChange: Boolean) {
            if (!isForeground) {
                smsDirty = true
                return
            }
            observerHandler.removeCallbacks(reloadFromObserver)
            observerReloadScheduled = true
            observerHandler.postDelayed(reloadFromObserver, OBSERVER_DEBOUNCE_MS)
        }
    }
    private val requestSmsRoleLauncher = registerForActivityResult(androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult()) { _ ->
        // Re-evaluate default status after user interaction
        setupDefaultSmsUi()
    }

    private val PERMISSION_REQUEST_CODE = 100

    // We'll ask for a few permissions, but only READ_SMS is required to show the threads list
    private val requestedPermissions = arrayOf(
        Manifest.permission.READ_SMS,
        Manifest.permission.SEND_SMS,
        Manifest.permission.READ_CONTACTS,
        Manifest.permission.READ_PHONE_STATE // needed to reliably map subscriptionId to SIM slot
    )

    private var onboardingUiState by mutableStateOf(OnboardingUiState())
    private var lastAppliedAllTabEnabled: Boolean = false
    private var permissionRequired by mutableStateOf(false)
    private var showOnboarding by mutableStateOf(true)
    private var promoMuted by mutableStateOf(false)
    private var showGroupNotice by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        AppCompatDelegate.setDefaultNightMode(AppSettings.getThemeMode(this))
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        lastAppliedAllTabEnabled = AppSettings.getAllTabEnabled(this)
        lastShowSenderLogos = AppSettings.getShowSenderLogos(this)
        lastGroupSenders = AppSettings.getGroupSenders(this)
        inbox.configure(lastAppliedAllTabEnabled, AppSettings.getDefaultTab(this))

        WhatsNew.load(this)
        showGroupNotice = !AppSettings.getGroupSendersNoticeSeen(this)
        setContent {
            CleanSmsTheme {
                if (showOnboarding) {
                    OnboardingScreen(
                        state = onboardingUiState,
                        onSetDefault = ::requestDefaultSmsRole,
                        onAllowBackground = { BackgroundAccess.request(this) },
                        onContinue = ::completeOnboarding,
                    )
                } else {
                    MainContent()
                }
            }
        }

        onBackPressedDispatcher.addCallback(this, object : androidx.activity.OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                when {
                    inbox.searchMode -> inbox.exitSearchMode()
                    inbox.selectionMode -> inbox.exitSelectionMode()
                    mainTab != MainTab.MESSAGES -> mainTab = MainTab.MESSAGES
                    else -> {
                        isEnabled = false
                        onBackPressedDispatcher.onBackPressed()
                        isEnabled = true
                    }
                }
            }
        })
        setupDefaultSmsUi()
        // Stay registered while covered by other screens (a conversation, Settings): changes they
        // make mark the inbox dirty instead of being missed, and the observer is unregistered in onDestroy.
        contentResolver.registerContentObserver(Telephony.Sms.CONTENT_URI, true, smsObserver)
        // OTPs older than the keep time (24 hours by default) are due for deletion; this also arms the next alarm.
        OtpCleanupReceiver.request(this)
    }

    override fun onResume() {
        super.onResume()
        isForeground = true
        // Re-check after potential default change (leaving onboarding forces a fresh read there)
        setupDefaultSmsUi()
        // If the All-tab preference changed in Settings, simplest path is to rebuild the activity.
        if (AppSettings.getAllTabEnabled(this) != lastAppliedAllTabEnabled) {
            recreate()
            return
        }
        if (hasReadPermission()) {
            val reloadNeededForSms = smsDirty
            val reloadNeeded = applyInboxPreferences(forceReload = smsDirty)
            if (reloadNeeded) {
                smsDirty = false
                inbox.reload()
                if (reloadNeededForSms) {
                    if (mainTab == MainTab.REMINDERS) {
                        reminders.reload()
                        remindersDirty = false
                    } else {
                        remindersDirty = true
                    }
                }
            }
            inbox.syncRulesIfChanged()
        }
        promoMuted = !AppSettings.getPromoNotificationsEnabled(this)
    }

    /**
     * Settings changes that the inbox shows. Turning sender logos on or off only remaps the avatars
     * already in memory, and grouping regroups the exact-thread rows already in memory; only a
     * pending provider change (or both at once) needs a reload. Returns whether a reload was started.
     */
    private fun applyInboxPreferences(forceReload: Boolean): Boolean {
        val logos = AppSettings.getShowSenderLogos(this)
        val grouped = AppSettings.getGroupSenders(this)
        val groupingChanged = grouped != lastGroupSenders
        val logosChanged = logos != lastShowSenderLogos
        lastShowSenderLogos = logos
        lastGroupSenders = grouped
        if (forceReload) return true
        if (groupingChanged && logosChanged) return true
        if (groupingChanged) inbox.applyGroupSenders(grouped)
        if (logosChanged) inbox.applyShowSenderLogos(logos)
        return false
    }

    override fun onPause() {
        isForeground = false
        if (observerReloadScheduled) {
            observerHandler.removeCallbacks(reloadFromObserver)
            observerReloadScheduled = false
            smsDirty = true // a change whose debounce hadn't fired yet still gets picked up on return
        }
        super.onPause()
    }

    override fun onDestroy() {
        observerHandler.removeCallbacks(reloadFromObserver)
        contentResolver.unregisterContentObserver(smsObserver)
        super.onDestroy()
    }

    private fun setupDefaultSmsUi() {
        val isDefault = DefaultSmsHelper.isDefaultSmsApp(this)
        val isBatteryOptimizationIgnored = BackgroundAccess.isAllowed(this)
        val wasOnboarding = showOnboarding
        onboardingUiState = OnboardingUiState(isDefault, isBatteryOptimizationIgnored)
        
        // Auto Backup restores the flag after a reinstall, but not the SMS role. Without the role setup starts over,
        // and only Continue ends it: becoming the default app mustn't skip past the background step.
        if (!isDefault) AppSettings.setOnboardingCompleted(this, false)
        val hasCompletedOnboarding = AppSettings.isOnboardingCompleted(this)
        
        Log.d("DefaultSmsUI", "isDefault=$isDefault pkg=${packageName} batteryIgnored=$isBatteryOptimizationIgnored hasCompletedOnboarding=$hasCompletedOnboarding")
        
        // Background access is optional: the banner asks for it
        if (!isDefault || !hasCompletedOnboarding) {
            showOnboarding = true
            permissionRequired = false
        } else {
            showOnboarding = false
            if (hasReadPermission()) {
                // Coming out of onboarding needs a fresh read; otherwise only load once (onResume reloads on change).
                showThreadsUi(forceReload = wasOnboarding && !inbox.loaded)
            } else {
                showInstructionsUi()
                ActivityCompat.requestPermissions(this, requestedPermissions, PERMISSION_REQUEST_CODE)
            }
        }
    }

    private fun requestDefaultSmsRole() {
        try {
            val roleManager = getSystemService(RoleManager::class.java)
            val intent = if (roleManager != null && roleManager.isRoleAvailable(RoleManager.ROLE_SMS)) {
                roleManager.createRequestRoleIntent(RoleManager.ROLE_SMS)
            } else {
                Intent(Telephony.Sms.Intents.ACTION_CHANGE_DEFAULT).apply {
                    putExtra(Telephony.Sms.Intents.EXTRA_PACKAGE_NAME, packageName)
                }
            }
            requestSmsRoleLauncher.launch(intent)
        } catch (e: RuntimeException) {
            Log.w("DefaultSms", "Role request failed: ${e.message}")
        }
    }

    private fun completeOnboarding() {
        if (!onboardingUiState.isDefaultSmsApp) return

        AppSettings.setOnboardingCompleted(this)
        showOnboarding = false

        if (hasReadPermission()) {
            showThreadsUi(forceReload = true)
        } else {
            showInstructionsUi()
            ActivityCompat.requestPermissions(this, requestedPermissions, PERMISSION_REQUEST_CODE)
        }
        maybeRequestBackgroundAccess()
    }

    /** Android only exempts an app from battery optimization after the user confirms its dialog, so ask once automatically. */
    private fun maybeRequestBackgroundAccess() {
        if (showOnboarding || !hasReadPermission()) return
        if (BackgroundAccess.isAllowed(this) || AppSettings.hasAskedBackgroundAccess(this)) return
        BackgroundAccess.request(this)
    }

    @Composable
    private fun MainContent() {
        val windowWidth = rememberWindowWidth()
        val inboxMessage = inbox.message
        val undoLabel = stringResource(R.string.snackbar_undo)
        LaunchedEffect(inboxMessage?.id) {
            val m = inboxMessage ?: return@LaunchedEffect
            val undoIds = m.undoEntryIds
            val result = snackbarHostState.showSnackbar(
                message = m.text,
                actionLabel = undoIds?.takeIf { it.isNotEmpty() }?.let { undoLabel },
            )
            if (result == SnackbarResult.ActionPerformed && !undoIds.isNullOrEmpty()) {
                inbox.undoDelete(undoIds)
            }
            inbox.consumeMessage(m.id)
        }
        // The floating nav tucks away while a main list scrolls down and comes back for any change
        // of context: tab/page switch, search, selection, dialog, keyboard, reload or jump to top.
        val density = LocalDensity.current
        val imeVisible = WindowInsets.ime.getBottom(density) > 0
        val scrollHide = rememberScrollHideState()
        LaunchedEffect(
            mainTab, inbox.searchMode, inbox.selectionMode, inbox.showDeleteDialog, imeVisible,
            inbox.loaded, inbox.unreadOnly, inbox.selectedPageIndex, inbox.scrollToTopRequest,
            inbox.reloadCount, reminders.reloadCount, reminders.loadFailed,
            inbox.allThreads, inbox.otpMessages, inbox.allTabItems, inbox.starredItems, inbox.searchResults,
            reminders.reminders, reminders.doneIds,
        ) { scrollHide.show() }
        val showNavigation = !inbox.selectionMode
        val floatingNav = windowWidth == WindowWidth.COMPACT && showNavigation
        val navHidden = scrollHide.hidden && !inbox.searchMode && !inbox.selectionMode &&
            !inbox.showDeleteDialog && !imeVisible
        Scaffold(
            // Lets the baseline profile generator (UiAutomator) find composables by their test tags
            modifier = Modifier.semantics { testTagsAsResourceId = true },
            contentWindowInsets = WindowInsets(0),
            snackbarHost = {
                SnackbarHost(
                    snackbarHostState,
                    // Keep snackbars clear of the floating pill (plus its bottom margin)
                    modifier = if (floatingNav) Modifier.padding(bottom = 92.dp) else Modifier,
                )
            },
        ) { padding ->
            if (windowWidth == WindowWidth.COMPACT) {
                Box(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding)) {
                    TabContent(windowWidth, scrollHide)
                    if (showNavigation) {
                        // Nav pill + FAB morph into the bottom search box (and back) in place; the same
                        // row slides down and fades when the lists scroll down.
                        SearchMorphBottomBar(
                            searchMode = inbox.searchMode,
                            selected = mainTab,
                            searchQuery = inbox.searchQuery,
                            onSelect = ::selectTab,
                            onSearch = ::openSearch,
                            onSettings = ::openSettings,
                            onCloseSearch = inbox::exitSearchMode,
                            onSearchQueryChange = inbox::updateSearchQuery,
                            onCompose = { startActivity(Intent(this@MainActivity, NewMessageActivity::class.java)) },
                            modifier = Modifier.align(Alignment.BottomCenter),
                            hidden = navHidden,
                        )
                    }
                }
            } else {
                Row(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding)) {
                    if (showNavigation) {
                        MainNavigationRail(
                            selected = mainTab,
                            onSelect = ::selectTab,
                            searchSelected = inbox.searchMode,
                            onSearch = ::openSearch,
                            onSettings = ::openSettings,
                        )
                    }
                    Box(Modifier.weight(1f).fillMaxHeight()) {
                        TabContent(windowWidth, scrollHide)
                        if (!inbox.selectionMode) {
                            AnimatedBottomSearchBar(
                                visible = inbox.searchMode,
                                query = inbox.searchQuery,
                                onQueryChange = inbox::updateSearchQuery,
                                onClose = inbox::exitSearchMode,
                                modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth(),
                            )
                        }
                    }
                }
            }
        }
    }

    @Composable
    private fun TabContent(windowWidth: WindowWidth, scrollHide: ScrollHideState) {
        if (windowWidth == WindowWidth.COMPACT) {
            Box(
                Modifier
                    .fillMaxSize()
                    .nestedScroll(scrollHide.nestedScrollConnection)
                    .revealHiddenBarOnTap(scrollHide),
            ) {
                TabBody()
            }
        } else {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                Box(
                    Modifier
                        .fillMaxHeight()
                        .widthIn(max = 720.dp)
                        .nestedScroll(scrollHide.nestedScrollConnection)
                        .revealHiddenBarOnTap(scrollHide),
                ) {
                    TabBody()
                }
            }
        }
    }

    @Composable
    private fun TabBody() {
        val reducedMotion = rememberReducedMotion()
        AnimatedContent(
            targetState = mainTab,
            transitionSpec = {
                if (reducedMotion) {
                    fadeIn(snap()) togetherWith fadeOut(snap())
                } else {
                    // Messages -> Reminders moves left, back moves right, with a short eased slide
                    // and fade so the page swap reads as a move rather than a cut.
                    val forward = targetState.ordinal > initialState.ordinal
                    val enter = fadeIn(snappyEffectsSpec()) +
                        slideInHorizontally(pageEffectsSpec()) { width -> if (forward) width / 8 else -width / 8 }
                    val exit = fadeOut(quickEffectsSpec()) +
                        slideOutHorizontally(pageEffectsSpec()) { width -> if (forward) -width / 8 else width / 8 }
                    (enter togetherWith exit).using(
                        SizeTransform(clip = false, sizeAnimationSpec = { _, _ -> snap() }),
                    )
                }
            },
            label = "mainTab",
            modifier = Modifier.fillMaxSize(),
        ) { tab ->
            Box(Modifier.fillMaxSize()) {
                when (tab) {
                    MainTab.MESSAGES -> Inbox()
                    MainTab.REMINDERS -> RemindersScreen(
                        reminders = reminders.reminders,
                        doneIds = reminders.doneIds,
                        loadFailed = reminders.loadFailed,
                        onToggleDone = reminders::toggleDone,
                        onOpenReminder = { reminders.openSource(it, ::startActivity) },
                    )
                }
            }
        }
    }

    @Composable
    private fun Inbox() {
        InboxScreen(
            pages = inbox.pages,
            selectedPageIndex = inbox.selectedPageIndex,
            scrollToTopRequest = inbox.scrollToTopRequest,
            allThreads = inbox.allThreads,
            otpMessages = inbox.otpMessages,
            allItems = inbox.allTabItems,
            starredItems = inbox.starredItems,
            searchResults = inbox.searchResults,
            searchMode = inbox.searchMode,
            searchQuery = inbox.searchQuery,
            unreadOnly = inbox.unreadOnly,
            loaded = inbox.loaded,
            selectionMode = inbox.selectionMode,
            selectedThreadIds = inbox.selectedThreadIds,
            selectedMessageIds = inbox.selectedMessageIds,
            promoMuted = promoMuted,
            permissionRequired = permissionRequired,
            showDeleteDialog = inbox.showDeleteDialog,
            onPageSelected = inbox::selectPage,
            onSearchModeChange = { enabled -> if (enabled) inbox.enterSearchMode() else inbox.exitSearchMode() },
            onSearchQueryChange = inbox::updateSearchQuery,
            onUnreadOnlyChange = inbox::setUnreadFilter,
            onOpenStats = {},
            onOpenBlocked = { startActivity(Intent(this, BlockedActivity::class.java)) },
            selectedSenderRules = inbox.selectedSenderRules,
            onSenderRule = inbox::setRuleForSelection,
            onOpenTrash = { startActivity(Intent(this, TrashActivity::class.java)) },
            onOpenSettings = { startActivity(Intent(this, SettingsActivity::class.java)) },
            onNewMessage = { startActivity(Intent(this, NewMessageActivity::class.java)) },
            onThreadClick = ::handleThreadClick,
            onThreadAvatarClick = ::handleThreadAvatarClick,
            onThreadLongClick = inbox::startThreadSelection,
            onOtpClick = ::handleOtpClick,
            onOtpAvatarClick = ::handleOtpAvatarClick,
            onOtpLongClick = { inbox.startMessageSelection(it.messageId) },
            onCopyOtp = ::copyOtp,
            onMessageClick = ::handleSearchResultClick,
            onMessageLongClick = { inbox.startMessageSelection(it.messageId) },
            onSelectAll = inbox::toggleSelectAll,
            allSelected = inbox.allSelectedOnPage,
            onExitSelection = inbox::exitSelectionMode,
            onMarkAsRead = inbox::markSelectionAsRead,
            selectionHasUnread = inbox.selectionHasUnread,
            onMarkAsUnread = inbox::markSelectionAsUnread,
            onDeleteRequest = inbox::confirmDeleteSelection,
            onDeleteConfirm = inbox::performDeletion,
            onDeleteDismiss = { inbox.showDeleteDialog = false },
            onReorderPages = inbox::reorderPages,
            showGroupNotice = showGroupNotice,
            onGroupNoticeSeen = {
                showGroupNotice = false
                AppSettings.setGroupSendersNoticeSeen(this)
            },
            onOpenInboxSettings = { startActivity(SettingsActivity.intent(this, SettingsSection.INBOX)) },
        )
    }

    private fun openSettings() {
        startActivity(Intent(this@MainActivity, SettingsActivity::class.java))
    }

    private fun openSearch() {
        if (inbox.searchMode) return
        mainTab = MainTab.MESSAGES
        inbox.enterSearchMode()
    }

    private fun selectTab(tab: MainTab) {
        if (inbox.searchMode) inbox.exitSearchMode()
        if (tab == mainTab) {
            when (tab) {
                MainTab.MESSAGES -> inbox.selectPage(inbox.selectedPageIndex)
                MainTab.REMINDERS -> reloadRemindersIfNeeded()
            }
            return
        }
        mainTab = tab
        when (tab) {
            MainTab.REMINDERS -> reloadRemindersIfNeeded()
            MainTab.MESSAGES -> Unit
        }
    }

    /** Reminders only refresh when never loaded or when SMS changed since: switching tabs is instant. */
    private fun reloadRemindersIfNeeded() {
        if (!hasReadPermission()) return
        if (remindersDirty || reminders.reminders == null) {
            reminders.reload()
            remindersDirty = false
        }
    }

    private fun showMessage(text: String) {
        lifecycleScope.launch {
            snackbarHostState.showSnackbar(text)
        }
    }

    private fun showThreadsUi(forceReload: Boolean = false) {
        permissionRequired = false
        if (forceReload) inbox.reload() else inbox.ensureLoaded()
    }





    private fun openThreadDetail(threadItem: ThreadItem, targetMessageId: Long? = null) {
        startActivity(
            ThreadDetailActivity.intent(
                context = this,
                threadId = threadItem.threadId,
                address = threadItem.nameOrAddress,
                contactName = threadItem.contactName,
                photoUri = threadItem.contactPhotoUri,
                lookupUri = threadItem.contactLookupUri,
                category = threadItem.category,
                targetMessageId = targetMessageId,
            ),
        )
    }

    private fun openThreadDetailFromOtp(item: OtpMessageItem) {
        val existingThread = inbox.allThreads.firstOrNull { item.threadId in it.threadIds }
        val threadItem = if (existingThread != null) {
            existingThread.copy(
                contactName = existingThread.contactName ?: item.contactName,
                contactPhotoUri = existingThread.contactPhotoUri ?: item.contactPhotoUri,
                contactLookupUri = existingThread.contactLookupUri ?: item.contactLookupUri
            )
        } else {
            val category = CategoryStorage.getCategoryOrCompute(this, item.address, item.threadId)
            ThreadItem(
                threadId = item.threadId,
                nameOrAddress = item.address,
                date = item.date,
                snippet = item.body,
                contactName = item.contactName,
                contactPhotoUri = item.contactPhotoUri,
                contactLookupUri = item.contactLookupUri,
                category = category
            )
        }
        openThreadDetail(threadItem, item.messageId)
    }

    private fun handleThreadClick(item: ThreadItem) {
        if (inbox.selectionMode) {
            inbox.toggleThreadSelection(item)
        } else {
            openThreadDetail(item)
        }
    }

    private fun handleThreadAvatarClick(item: ThreadItem) {
        if (inbox.selectionMode) {
            inbox.toggleThreadSelection(item)
            return
        }
        if (item.hasSavedContact) {
            openContactFromThread(item)
        } else if (item.category == MessageCategory.PERSONAL) {
            // Only offer add-to-contacts for Personal category
            openAddContactIntent(item.nameOrAddress)
        }
    }

    private fun openAddContactIntent(phoneNumber: String) {
        val intent = Intent(Intent.ACTION_INSERT).apply {
            type = ContactsContract.Contacts.CONTENT_TYPE
            putExtra(ContactsContract.Intents.Insert.PHONE, phoneNumber)
        }
        try {
            startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            showMessage(getString(R.string.toast_contact_not_found))
        }
    }

    private fun handleOtpClick(item: OtpMessageItem) {
        if (inbox.selectionMode) {
            inbox.toggleMessageSelection(item.messageId)
        } else {
            openThreadDetailFromOtp(item)
        }
    }

    private fun handleOtpAvatarClick(item: OtpMessageItem) {
        if (inbox.selectionMode) {
            inbox.toggleMessageSelection(item.messageId)
            return
        }
        if (item.hasSavedContact) {
            openContactFromOtp(item)
        }
        // OTP messages are service messages - no add-to-contacts for unknown senders
    }













    private fun openContactFromThread(item: ThreadItem) {
        if (!hasContactsPermission() || item.contactName.isNullOrBlank()) return
        openContactForAddress(item.contactLookupUri, item.nameOrAddress, item.contactName, item.contactPhotoUri)
    }

    private fun openContactFromOtp(item: OtpMessageItem) {
        if (!hasContactsPermission() || item.contactName.isNullOrBlank()) return
        openContactForAddress(item.contactLookupUri, item.address, item.contactName, item.contactPhotoUri)
    }

    private fun openContactForAddress(
        lookupUriString: String?,
        rawAddress: String,
        contactName: String?,
        contactPhotoUri: String?
    ) {
        val existingUri = lookupUriString?.let { it.toUri() }
        if (existingUri != null) {
            launchContactIntent(existingUri)
            return
        }
        lifecycleScope.launch {
            val resolvedUri = withContext(Dispatchers.IO) {
                ContactDirectory.findLookupUri(this@MainActivity, rawAddress, contactName, contactPhotoUri)
            }
            if (resolvedUri != null) {
                launchContactIntent(resolvedUri)
            } else {
                showMessage(getString(R.string.toast_contact_not_found))
            }
        }
    }

    private fun launchContactIntent(contactUri: Uri) {
        try {
            val intent = Intent(Intent.ACTION_VIEW, contactUri)
            startActivity(intent)
        } catch (e: ActivityNotFoundException) {
            Log.w("MainActivity", "Failed to open contact: ${e.javaClass.simpleName}")
            showMessage(getString(R.string.toast_contact_not_found))
        }
    }

    private fun showInstructionsUi() {
        permissionRequired = true
    }

    private fun hasReadPermission(): Boolean {
        return ContextCompat.checkSelfPermission(this, Manifest.permission.READ_SMS) == PackageManager.PERMISSION_GRANTED
    }

    private fun hasContactsPermission() = ContactDirectory.hasPermission(this)

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == PERMISSION_REQUEST_CODE) {
            if (hasReadPermission()) {
                showThreadsUi(forceReload = true)
                maybeRequestBackgroundAccess()
            } else {
                showInstructionsUi()
            }
        }
    }




    // ========== Overflow Menu ==========
    



    private fun copyOtp(code: String) {
        val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager?
        clipboard?.setPrimaryClip(ClipData.newPlainText("OTP", code))
        showMessage(getString(R.string.toast_otp_copied))
    }


    

    
    
    
    
    private fun handleSearchResultClick(item: SearchResultItem) {
        if (inbox.selectionMode) {
            inbox.toggleMessageSelection(item.messageId)
            return
        }
        // Find or create thread item to navigate
        val existingThread = inbox.allThreads.firstOrNull { item.threadId in it.threadIds }
        val threadItem = existingThread ?: ThreadItem(
            threadId = item.threadId,
            nameOrAddress = item.sender,
            date = item.date,
            snippet = item.body,
            contactName = item.senderDisplay,
            contactPhotoUri = item.contactPhotoUri,
            contactLookupUri = item.contactLookupUri,
            category = item.category
        )
        
        openThreadDetail(threadItem, item.messageId)
    }

    private companion object {
        const val OBSERVER_DEBOUNCE_MS = 300L
    }
}
