package com.cleanersms

import android.app.Application
import android.content.ContentValues
import android.database.Cursor
import android.database.sqlite.SQLiteException
import android.net.Uri
import android.provider.Telephony
import android.util.Log
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.app.NotificationManagerCompat
import androidx.core.net.toUri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.cleanersms.ui.inbox.InboxPage
import com.cleanersms.ui.inbox.key
import com.cleanersms.ui.inbox.orderPages
import java.util.LinkedHashMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * A one-shot snackbar message from the inbox. [undoEntryIds] holds the trash entries a delete
 * moved when the action can still be undone.
 */
data class InboxMessage(val id: Long, val text: String, val undoEntryIds: Set<Long>? = null)

/**
 * Inbox state and SMS provider work. Lives across configuration changes, so tabs, filters, search
 * and selection survive rotation; the Activity keeps navigation, onboarding and permissions.
 */
class InboxViewModel(application: Application) : AndroidViewModel(application) {
    private val app: Application get() = getApplication()
    private val resolver get() = app.contentResolver
    private val simSlots = SimSlots.resolver(application)
    private val otpFetchLimit = 200
    private val categories = listOf(
        MessageCategory.PERSONAL,
        MessageCategory.TRANSACTIONAL,
        MessageCategory.SERVICE,
        MessageCategory.PROMOTIONAL,
        MessageCategory.GOVERNMENT,
    )

    var pages by mutableStateOf<List<InboxPage>>(emptyList()); private set
    var selectedPageIndex by mutableIntStateOf(0); private set
    var scrollToTopRequest by mutableIntStateOf(0); private set
    var allThreads by mutableStateOf<List<ThreadItem>>(emptyList()); private set
    var otpMessages by mutableStateOf<List<OtpMessageItem>>(emptyList()); private set
    var allTabItems by mutableStateOf<List<SearchResultItem>>(emptyList()); private set
    /** Every All-tab message before the unread filter, so toggling the chip filters in memory. */
    private var allTabMessages: List<SearchResultItem>? = null
    var starredItems by mutableStateOf<List<SearchResultItem>>(emptyList()); private set
    /** The first load has finished, so empty lists really mean no messages. */
    var loaded by mutableStateOf(false); private set
    /** Goes up on every reload request, so the shell can bring a hidden bar back when the list refreshes. */
    var reloadCount by mutableIntStateOf(0); private set
    var unreadOnly by mutableStateOf(false); private set
    var selectionMode by mutableStateOf(false); private set
    var selectedThreadIds by mutableStateOf<Set<Long>>(emptySet()); private set
    var selectedMessageIds by mutableStateOf<Set<Long>>(emptySet()); private set
    var showDeleteDialog by mutableStateOf(false)
    var searchMode by mutableStateOf(false); private set
    var searchQuery by mutableStateOf(""); private set
    var searchResults by mutableStateOf<List<SearchResultItem>>(emptyList()); private set
    /** Latest snackbar event; MainActivity shows it and calls [consumeMessage] when done. */
    var message: InboxMessage? by mutableStateOf(null); private set
    private var nextMessageId = 0L
    private var allMessagesForSearch: List<SearchResultItem> = emptyList()
    private var searchCorpusVersion = 0

    /** Conversations with blocked senders: left out of every list here, search included. */
    @Volatile private var blockedThreadIds: Set<Long> = emptySet()

    private var configuredAllTab: Boolean? = null
    private var inboxLoad: Job? = null
    private var inboxReloadPending = false
    private var allTabLoad: Job? = null
    private var searchLoad: Job? = null
    private var searchDebounce: Job? = null
    private var ruleSyncJob: Job? = null
    private var pendingRuleSyncVersion: Long? = null
    /** The SenderRules version the current lists already reflect. */
    private var appliedRuleVersion: Long = SenderRules.version
    /** Blocked sender keys as last loaded, to spot an unblock that needs a provider reload. */
    private var loadedBlockedKeys: Set<String> = emptySet()

    private data class LoadedInbox(
        val ruleVersion: Long,
        val threads: List<ThreadItem>,
        val otpMessages: List<OtpMessageItem>,
        val starredItems: List<SearchResultItem>,
        val blockedThreadIds: Set<Long>,
        val blockedKeys: Set<String>,
    )

    /** Builds the pages once; again only when the All-tab setting changed (then lands on the default tab). */
    fun configure(allTabEnabled: Boolean, defaultTab: AppSettings.DefaultTab) {
        if (configuredAllTab == allTabEnabled) return
        configuredAllTab = allTabEnabled
        pages = buildPagerPages(allTabEnabled)
        selectedPageIndex = getInitialPageIndexForTab(defaultTab)
        pruneSelection()
    }

    /**
     * Query the SMS content provider and build a list of ThreadItem where each thread appears once
     * with the most recent message's date and snippet. We query content://sms sorted by date desc
     * and pick the first message we see for each thread_id.
     */
    private fun loadSmsThreads(): List<ThreadItem> {
        val rulesOf = SenderRules.lookup(app)
        val uri: Uri = "content://sms".toUri()
        val projection = arrayOf("thread_id", "address", "date", "body", "read", "_id", "type")
        val markedUnread = MarkedUnread.ids(app)
        val threadsMarkedUnread = mutableSetOf<Long>()
        val sortOrder = "date DESC"
        val cursor: Cursor? = resolver.query(uri, projection, null, null, sortOrder)
        val map = LinkedHashMap<Long, ThreadItem>()
        val unreadCounts = mutableMapOf<Long, Int>()
        val threadsWithSpam = mutableSetOf<Long>()

        cursor?.use { c ->
            val idxThread = c.getColumnIndex("thread_id")
            val idxAddress = c.getColumnIndex("address")
            val idxDate = c.getColumnIndex("date")
            val idxBody = c.getColumnIndex("body")
            val idxRead = c.getColumnIndex("read")
            val idxId = c.getColumnIndex("_id")

            while (c.moveToNext()) {
                val threadId = if (idxThread >= 0) c.getLong(idxThread) else -1L
                val body = if (idxBody >= 0) c.getString(idxBody) ?: "" else ""
                val address = if (idxAddress >= 0) c.getString(idxAddress) ?: "Unknown" else "Unknown"
                val messageId = if (idxId >= 0) c.getLong(idxId) else -1L

                // Check if this message is spam
                if (SpamDetector.isSpam(body)) {
                    threadsWithSpam.add(threadId)
                }
                
                if (!map.containsKey(threadId)) {
                    val date = if (idxDate >= 0) c.getLong(idxDate) else 0L
                    
                    // Categorize the thread
                    val category = CategoryStorage.getCategoryOrCompute(app, address, threadId)
                    
                    map[threadId] = ThreadItem(
                        threadId,
                        address,
                        date,
                        body,
                        category = category,
                        rules = rulesOf(address),
                        brandName = SenderBrands.displayName(app, address),
                    )
                }
                val isUnread = idxRead >= 0 && c.getInt(idxRead) == 0
                if (isUnread && messageId in markedUnread) {
                    threadsMarkedUnread += threadId
                } else if (isUnread) {
                    unreadCounts[threadId] = (unreadCounts[threadId] ?: 0) + 1
                }
            }
        }

        return map.values.map { item ->
            val unread = unreadCounts[item.threadId] ?: 0
            val hasSpam = threadsWithSpam.contains(item.threadId)
            item.copy(
                unreadCount = unread,
                markedUnread = item.threadId in threadsMarkedUnread,
                hasSpam = hasSpam,
            )
        }
    }

    private fun loadOtpMessages(blocked: Set<Long>): List<OtpMessageItem> {
        val uri: Uri = "content://sms".toUri()
    val projection = arrayOf("_id", "thread_id", "address", "body", "date", "type", "read", "sub_id")
        val selection = "type = ?"
        val selectionArgs = arrayOf("1") // Inbox / received messages
        val sortOrder = "date DESC"

        val results = mutableListOf<OtpMessageItem>()

        resolver.query(uri, projection, selection, selectionArgs, sortOrder)?.use { cursor ->
            val idxId = cursor.getColumnIndex("_id")
            val idxThread = cursor.getColumnIndex("thread_id")
            val idxAddress = cursor.getColumnIndex("address")
            val idxBody = cursor.getColumnIndex("body")
            val idxDate = cursor.getColumnIndex("date")
            val idxRead = cursor.getColumnIndex("read")
            val idxSubId = cursor.getColumnIndex("sub_id")

            while (cursor.moveToNext() && results.size < otpFetchLimit) {
                if (idxThread >= 0 && cursor.getLong(idxThread) in blocked) continue
                val body = if (idxBody >= 0) cursor.getString(idxBody) ?: "" else ""
                val otpCode = extractOtpFromBody(body)
                if (otpCode != null) {
                    val messageId = if (idxId >= 0) cursor.getLong(idxId) else -1L
                    val threadId = if (idxThread >= 0) cursor.getLong(idxThread) else -1L
                    val address = if (idxAddress >= 0) {
                        cursor.getString(idxAddress)?.takeIf { it.isNotBlank() } ?: "Unknown"
                    } else "Unknown"
                    val date = if (idxDate >= 0) cursor.getLong(idxDate) else 0L
                    val isRead = idxRead >= 0 && cursor.getInt(idxRead) != 0
                    if (messageId != -1L && threadId != -1L) {
                        val subIdRaw = if (idxSubId >= 0) cursor.getInt(idxSubId) else -1
                        val subscriptionId = if (subIdRaw >= 0) subIdRaw else null
                        val simSlot = subscriptionId?.let(simSlots::slotFor)
                        results.add(
                            OtpMessageItem(
                                messageId = messageId,
                                threadId = threadId,
                                address = address,
                                body = body,
                                date = date,
                                otpCode = otpCode,
                                subscriptionId = subscriptionId,
                                simSlot = simSlot,
                                isRead = isRead
                            )
                        )
                    }
                }
            }
        }

        return results
    }

    private fun extractOtpFromBody(body: String?): String? {
        if (body.isNullOrBlank()) return null
        return CategoryClassifier.extractHighPrecisionOtp(body)
    }

    private fun queryAllMessagesForSearch(
        threadsById: Map<Long, ThreadItem>,
        selection: String? = null,
        blocked: Set<Long> = blockedThreadIds,
    ): List<SearchResultItem> {
        val uri = "content://sms".toUri()
        val projection = arrayOf("_id", "thread_id", "address", "body", "date", "type", "read", "sub_id")
        val sortOrder = "date DESC"

        val results = mutableListOf<SearchResultItem>()

        try {
            resolver.query(uri, projection, selection, null, sortOrder)?.use { cursor ->
                val idxId = cursor.getColumnIndex("_id")
                val idxThreadId = cursor.getColumnIndex("thread_id")
                val idxAddress = cursor.getColumnIndex("address")
                val idxBody = cursor.getColumnIndex("body")
                val idxDate = cursor.getColumnIndex("date")
                val idxRead = cursor.getColumnIndex("read")
                val idxSubId = cursor.getColumnIndex("sub_id")

                while (cursor.moveToNext()) {
                    val messageId = if (idxId >= 0) cursor.getLong(idxId) else continue
                    val threadId = if (idxThreadId >= 0) cursor.getLong(idxThreadId) else -1L
                    if (threadId in blocked) continue
                    val address = if (idxAddress >= 0) cursor.getString(idxAddress) ?: "" else ""
                    val body = if (idxBody >= 0) cursor.getString(idxBody) ?: "" else ""
                    val date = if (idxDate >= 0) cursor.getLong(idxDate) else 0L
                    val read = if (idxRead >= 0) cursor.getInt(idxRead) else 1
                    val subIdRaw = if (idxSubId >= 0) cursor.getInt(idxSubId) else -1
                    val subscriptionId = if (subIdRaw >= 0) subIdRaw else null
                    val simSlot = subscriptionId?.let(simSlots::slotFor)

                    if (body.isBlank()) continue

                    // Contact info and category come from the already-enriched thread list
                    val existingThread = threadsById[threadId]
                    val contactName = existingThread?.contactName
                    val contactPhotoUri = existingThread?.contactPhotoUri
                    val contactLookupUri = existingThread?.contactLookupUri
                    val category = existingThread?.category ?: MessageCategory.UNKNOWN

                    results.add(SearchResultItem(
                        messageId = messageId,
                        threadId = threadId,
                        sender = address,
                        senderDisplay = contactName,
                        body = body,
                        date = date,
                        contactPhotoUri = contactPhotoUri,
                        contactLookupUri = contactLookupUri,
                        category = category,
                        isUnread = read == 0,
                        subscriptionId = subscriptionId,
                        simSlot = simSlot,
                    ))
                }
            }
        } catch (e: SecurityException) {
            Log.w(TAG, "Failed to query messages for search: ${e.javaClass.simpleName}")
        } catch (e: SQLiteException) {
            Log.w(TAG, "Failed to query messages for search: ${e.javaClass.simpleName}")
        }

        return results
    }

    /** Runs the (potentially thousands of messages) fuzzy match off the main thread. */
    private suspend fun searchResultsFor(query: String, corpus: List<SearchResultItem>): List<SearchResultItem> =
        withContext(Dispatchers.IO) {
            if (query.isBlank()) corpus.sortedByDescending { it.date } else FuzzySearch.search(corpus, query)
        }

    fun startThreadSelection(item: ThreadItem) {
        if (!selectionMode) {
            selectionMode = true
            selectedThreadIds = emptySet()
            selectedMessageIds = emptySet()
        }
        selectedThreadIds = selectedThreadIds + item.threadId
    }

    fun startMessageSelection(messageId: Long) {
        if (!selectionMode) {
            selectionMode = true
            selectedThreadIds = emptySet()
            selectedMessageIds = emptySet()
        }
        selectedMessageIds = selectedMessageIds + messageId
    }

    fun toggleThreadSelection(item: ThreadItem) {
        if (!selectionMode) {
            startThreadSelection(item)
            return
        }
        selectedThreadIds = if (item.threadId in selectedThreadIds) selectedThreadIds - item.threadId else selectedThreadIds + item.threadId
        if (selectionMode && selectionCount() == 0) {
            exitSelectionMode()
        }
    }

    fun toggleMessageSelection(messageId: Long) {
        if (!selectionMode) {
            startMessageSelection(messageId)
            return
        }
        selectedMessageIds = if (messageId in selectedMessageIds) selectedMessageIds - messageId else selectedMessageIds + messageId
        if (selectionMode && selectionCount() == 0) {
            exitSelectionMode()
        }
    }

    private fun updateSelectionUi() {
        if (selectionMode && selectionCount() == 0) exitSelectionMode()
    }

    fun exitSelectionMode() {
        if (!selectionMode && selectedThreadIds.isEmpty() && selectedMessageIds.isEmpty()) return
        selectionMode = false
        selectedThreadIds = emptySet()
        selectedMessageIds = emptySet()
    }

    /** What Select all acts on: the current page's threads, or its messages (unread only, if filtered). */
    private fun selectableOnPage(): Set<Long>? = when (val page = pages.getOrNull(selectedPageIndex)) {
        is InboxPage.Otp -> otpMessages.filter { !unreadOnly || it.isUnread }.map { it.messageId }.toSet()
        is InboxPage.CategoryPage -> allThreads.filter { it.category == page.category && (!unreadOnly || it.hasUnread) }.map { it.threadId }.toSet()
        InboxPage.All -> allTabItems.mapTo(HashSet()) { it.messageId } // already filtered
        InboxPage.Starred -> starredItems.filter { !unreadOnly || it.isUnread }.mapTo(HashSet()) { it.messageId }
        null -> null
    }

    /** Every page but the categories lists single messages. */
    private val messagePageSelected get() = pages.getOrNull(selectedPageIndex) !is InboxPage.CategoryPage

    /** Every listed message to its thread. */
    private fun threadsByMessage(): Map<Long, Long> = HashMap<Long, Long>().apply {
        otpMessages.forEach { put(it.messageId, it.threadId) }
        allTabItems.forEach { put(it.messageId, it.threadId) }
        starredItems.forEach { put(it.messageId, it.threadId) }
    }

    /** Everything Select all acts on is already selected, so the button now deselects. Snapshot-backed, so the UI follows it. */
    val allSelectedOnPage: Boolean
        get() {
            val ids = selectableOnPage() ?: return false
            return ids.isNotEmpty() && (if (messagePageSelected) selectedMessageIds else selectedThreadIds).containsAll(ids)
        }

    fun toggleSelectAll() {
        if (!selectionMode) return
        val ids = selectableOnPage() ?: return
        if (allSelectedOnPage) {
            if (messagePageSelected) selectedMessageIds = selectedMessageIds - ids else selectedThreadIds = selectedThreadIds - ids
            if (selectionCount() == 0) exitSelectionMode()
        } else {
            if (messagePageSelected) selectedMessageIds = selectedMessageIds + ids else selectedThreadIds = selectedThreadIds + ids
        }
    }

    /** The selected rows' conversations; a grouped row stands for several. */
    private fun selectedConversations(): Set<Long> = allThreads.filter { it.threadId in selectedThreadIds }.flatMapTo(HashSet()) { it.threadIds }

    private fun byConversation(threads: List<ThreadItem>): Map<Long, ThreadItem> = HashMap<Long, ThreadItem>().apply {
        threads.forEach { thread -> thread.threadIds.forEach { put(it, thread) } }
    }

    /** The conversations selected, or that the selected messages belong to. */
    private val selectedThreads: List<ThreadItem> by derivedStateOf {
        val viaMessages = if (selectedMessageIds.isEmpty()) emptySet() else threadsByMessage().filterKeys { it in selectedMessageIds }.values.toSet()
        allThreads.filter { it.threadId in selectedThreadIds || it.threadIds.any(viaMessages::contains) }
    }

    /** The rules every selected sender already has, so the menu offers to undo those. */
    val selectedSenderRules: Set<SenderRule> by derivedStateOf {
        selectedThreads.map { it.rules }.reduceOrNull { common, rules -> common intersect rules }.orEmpty()
    }

    fun setRuleForSelection(rule: SenderRule, on: Boolean) {
        val snapshot = currentSnapshot()
        val addresses = selectedThreads.flatMap { it.addresses }.distinct()
        exitSelectionMode() // see markSelectionAsRead
        if (addresses.isEmpty()) return
        viewModelScope.launch {
            // Persist off the main thread, then apply the same edit in memory on the tap's snapshot:
            // the row disappears / moves at once instead of waiting for a full SMS reload.
            val (versionAfter, mutated, blockedKeys) = withContext(Dispatchers.IO) {
                SenderRules.set(app, rule, addresses, on)
                val version = SenderRules.version
                val match = SenderRules.matcher(app)
                val blocked = SenderRules.senders(app, SenderRule.BLOCKED).mapTo(HashSet(), match)
                Triple(version, InboxMutations.applyRule(snapshot, rule, on, match, addresses.toSet()), blocked)
            }
            if (rule == SenderRule.BLOCKED) addresses.forEach { NotificationManagerCompat.from(app).cancel(it.hashCode()) } // one per sender
            message = InboxMessage(nextMessageId++, app.getString(rule.confirmation(on)))
            if (isCurrent(snapshot)) {
                applySnapshot(mutated)
                loadedBlockedKeys = blockedKeys
                appliedRuleVersion = versionAfter
            } else {
                syncRules(fromVersion = versionAfter)
            }
        }
    }

    fun confirmDeleteSelection() {
        val totalSelected = selectionCount()
        if (totalSelected == 0) {
            exitSelectionMode()
            return
        }
        showDeleteDialog = true
    }

    /** Any of the selection is unread, so the toolbar offers to mark it read; otherwise unread. */
    val selectionHasUnread: Boolean by derivedStateOf {
        allThreads.any { it.threadId in selectedThreadIds && it.hasUnread } ||
            selectedMessageIds.isNotEmpty() && (
                otpMessages.any { it.isUnread && it.messageId in selectedMessageIds } ||
                    (allTabItems.asSequence() + starredItems).any { it.isUnread && it.messageId in selectedMessageIds }
                )
    }

    fun markSelectionAsUnread() {
        val conversations = allThreads.filter { it.threadId in selectedThreadIds }.map { it.threadIds }
        val threadIds = conversations.flatten().toSet() + selectedThreadIds
        val messageIds = selectedMessageIds.toSet()
        val snapshot = currentSnapshot()
        exitSelectionMode() // see markSelectionAsRead
        applySnapshot(InboxMutations.markUnread(snapshot, threadIds, messageIds))
        viewModelScope.launch {
            val marked = withContext(Dispatchers.IO) { MarkedUnread.mark(app, conversations, messageIds) }
            val text = app.getString(if (marked) R.string.toast_messages_marked_unread else R.string.toast_messages_mark_unread_failed)
            message = InboxMessage(nextMessageId++, text)
            if (!marked) reload() // put the rows back if the provider refused the write
        }
    }

    fun markSelectionAsRead() {
        val threadIds = selectedConversations()
        val messageIds = selectedMessageIds.toSet()
        if (threadIds.isEmpty() && messageIds.isEmpty()) {
            exitSelectionMode()
            return
        }

        // Leave selection now, not when the write finishes: a late exit would wipe a new selection
        // the user started in the meantime. The ids are already captured above.
        val snapshot = currentSnapshot()
        exitSelectionMode()
        applySnapshot(InboxMutations.markRead(snapshot, threadIds, messageIds))
        viewModelScope.launch {
            val success = withContext(Dispatchers.IO) {
                val values = ContentValues(1).apply { put(Telephony.Sms.READ, 1) }
                try {
                    threadIds.forEach { threadId ->
                        resolver.update(
                            Telephony.Sms.CONTENT_URI,
                            values,
                            "${Telephony.Sms.THREAD_ID} = ? AND ${Telephony.Sms.READ} = 0",
                            arrayOf(threadId.toString()),
                        )
                    }
                    // In batches: select all on the All tab can be thousands
                    messageIds.chunked(200).forEach { ids ->
                        resolver.update(
                            Telephony.Sms.CONTENT_URI,
                            values,
                            "${Telephony.Sms._ID} IN (${ids.joinToString(",")}) AND ${Telephony.Sms.READ} = 0",
                            null,
                        )
                    }
                    true
                } catch (error: SecurityException) {
                    Log.w(TAG, "Failed to mark selection read: ${error.javaClass.simpleName}")
                    false
                } catch (error: IllegalArgumentException) {
                    Log.w(TAG, "Failed to mark selection read: ${error.javaClass.simpleName}")
                    false
                }.also { MarkReadReceiver.dismissSettledNotifications(app) }
            }
            val text = app.getString(if (success) R.string.toast_messages_marked_read else R.string.toast_messages_mark_read_failed)
            message = InboxMessage(nextMessageId++, text)
            if (!success) reload() // restore the unread look if the provider refused the write
        }
    }

    fun performDeletion() {
        showDeleteDialog = false
        val threadIds = selectedConversations()
        val messageIds = selectedMessageIds.toSet()
        if (threadIds.isEmpty() && messageIds.isEmpty()) {
            exitSelectionMode()
            return
        }
        val conversations = allThreads.filter { it.threadId in selectedThreadIds }.map { it.threadIds }
        val messageToThread = threadsByMessage()
        val filteredMessageIds = messageIds.filter { id ->
            val threadId = messageToThread[id]
            threadId == null || !threadIds.contains(threadId)
        }
        val snapshot = currentSnapshot()

        exitSelectionMode() // see markSelectionAsRead
        // Rows leave the list on the tap; the snackbar/Undo and any failure correction follow the write.
        applySnapshot(InboxMutations.delete(snapshot, threadIds, messageIds))
        viewModelScope.launch {
            val deleted = withContext(Dispatchers.IO) {
                (Trash.moveConversations(app, conversations) + Trash.moveMessages(app, filteredMessageIds))
                    .also { MarkReadReceiver.dismissSettledNotifications(app) }
            }
            val text = app.getString(
                if (deleted.isNotEmpty()) R.string.toast_messages_deleted else R.string.toast_messages_delete_failed,
            )
            message = if (deleted.isNotEmpty()) {
                InboxMessage(nextMessageId++, text, deleted)
            } else {
                InboxMessage(nextMessageId++, text)
            }
            if (deleted.isEmpty()) reload() // nothing left the store: put the rows back
        }
    }

    /** Re-applies sender rules changed on another screen (thread menu, Blocked list) without a provider query. */
    fun syncRulesIfChanged() {
        val version = SenderRules.version
        if (version == appliedRuleVersion) return
        syncRules(fromVersion = version)
    }

    private fun syncRules(fromVersion: Long) {
        if (!loaded || inboxLoad?.isActive == true) return
        if (ruleSyncJob?.isActive == true) {
            pendingRuleSyncVersion = fromVersion
            return
        }
        val snapshot = currentSnapshot()
        ruleSyncJob = viewModelScope.launch {
            val outcome = withContext(Dispatchers.IO) {
                val match = SenderRules.matcher(app)
                val blockedKeys = SenderRules.senders(app, SenderRule.BLOCKED).mapTo(HashSet(), match)
                if (InboxMutations.hasBlockedRuleRemoved(loadedBlockedKeys, blockedKeys)) {
                    null
                } else {
                    InboxMutations.resyncRules(snapshot, SenderRules.lookup(app)) to blockedKeys
                }
            }
            if (outcome == null) {
                // A sender was unblocked elsewhere: its conversations have to come back from the provider.
                pendingRuleSyncVersion = null
                reload()
                return@launch
            }
            if (!isCurrent(snapshot)) {
                pendingRuleSyncVersion = null
                reload()
                return@launch
            }
            applySnapshot(outcome.first)
            loadedBlockedKeys = outcome.second
            appliedRuleVersion = fromVersion
            val pending = pendingRuleSyncVersion
            pendingRuleSyncVersion = null
            if (pending != null || SenderRules.version != appliedRuleVersion) {
                syncRules(fromVersion = SenderRules.version)
            }
        }
    }

    /**
     * Settings › Show sender logos flipped while the inbox was in the background: recompute only the
     * avatar URIs of the rows already in memory, no SMS provider query and no reclassification.
     */
    fun applyShowSenderLogos(enabled: Boolean) {
        if (!loaded || inboxLoad?.isActive == true) return
        val snapshot = currentSnapshot()
        val currentSearch = searchResults
        val currentSearchCorpus = allMessagesForSearch
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                val logo = { address: String -> SenderBrands.logoUri(app, address) }
                val mutated = InboxMutations.applyShowSenderLogos(snapshot, enabled, logo)
                Triple(
                    mutated,
                    InboxMutations.applyShowSenderLogosToItems(currentSearch, mutated.threads, enabled, logo),
                    InboxMutations.applyShowSenderLogosToItems(currentSearchCorpus, mutated.threads, enabled, logo),
                )
            }
            if (!isCurrent(snapshot)) {
                reload() // provider/lists changed while we mapped: reload reads the new preference itself
                return@launch
            }
            applySnapshot(result.first)
            searchResults = result.second
            allMessagesForSearch = result.third
            searchCorpusVersion++
        }
    }

    /** Loads the inbox once the screen is actually ready for it (first launch, permissions granted). */
    fun ensureLoaded() {
        if (loaded || inboxLoad?.isActive == true) return
        reload()
    }

    private fun currentSnapshot() = InboxMutations.Snapshot(
        threads = allThreads,
        otpMessages = otpMessages,
        allTabItems = allTabItems,
        allTabMessages = allTabMessages,
        starredItems = starredItems,
        blockedThreadIds = blockedThreadIds,
    )

    /** True while no list was replaced since [snapshot] was taken (all lists are immutable). */
    private fun isCurrent(snapshot: InboxMutations.Snapshot): Boolean =
        allThreads === snapshot.threads &&
            otpMessages === snapshot.otpMessages &&
            allTabItems === snapshot.allTabItems &&
            starredItems === snapshot.starredItems

    private fun applySnapshot(snapshot: InboxMutations.Snapshot) {
        allThreads = snapshot.threads
        otpMessages = snapshot.otpMessages
        allTabItems = if (unreadOnly) snapshot.allTabItems.filter { it.isUnread } else snapshot.allTabItems
        allTabMessages = snapshot.allTabMessages
        starredItems = snapshot.starredItems
        blockedThreadIds = snapshot.blockedThreadIds
        if (blockedThreadIds.isNotEmpty()) {
            searchResults = searchResults.filterNot { it.threadId in blockedThreadIds }
            allMessagesForSearch = allMessagesForSearch.filterNot { it.threadId in blockedThreadIds }
        }
        pruneSelection()
        updateSelectionUi()
    }

    /** Clears [message] once the activity has shown it, unless a newer one replaced it. */
    fun consumeMessage(id: Long) {
        if (message?.id == id) message = null
    }

    /** Puts deleted messages back when the snackbar's Undo action is used. */
    fun undoDelete(entryIds: Set<Long>) {
        if (entryIds.isEmpty()) return
        viewModelScope.launch {
            withContext(Dispatchers.IO) { Trash.restore(app, entryIds) }
            if (message?.undoEntryIds == entryIds) message = null
            reload()
        }
    }

    private fun pruneSelection(): Boolean {
        var changed = false
        val validThreadIds = allThreads.map { it.threadId }.toSet()
        val validMessageIds = if (selectedMessageIds.isEmpty()) emptySet() else threadsByMessage().keys
        val retainedThreads = selectedThreadIds.intersect(validThreadIds)
        val retainedMessages = selectedMessageIds.intersect(validMessageIds)
        if (retainedThreads != selectedThreadIds) {
            selectedThreadIds = retainedThreads
            changed = true
        }
        if (retainedMessages != selectedMessageIds) {
            selectedMessageIds = retainedMessages
            changed = true
        }
        if (selectionMode && selectionCount() == 0) {
            exitSelectionMode()
            return true
        }
        return changed
    }

    fun setUnreadFilter(enabled: Boolean) {
        unreadOnly = enabled
        val all = allTabMessages
        if (all != null && pages.any { it is InboxPage.All }) {
            // Filter the messages already loaded instead of querying every SMS again on each chip tap.
            allTabItems = if (enabled) all.filter { it.isUnread } else all
            pruneSelection()
            updateSelectionUi()
        } else {
            updatePagerContent()
        }
    }

    /** The user dragged tabs into [newOrder]: keep the same page selected and remember the order. */
    fun reorderPages(newOrder: List<InboxPage>) {
        if (newOrder.toSet() != pages.toSet()) return
        val selected = pages.getOrNull(selectedPageIndex)
        pages = newOrder
        selectedPageIndex = newOrder.indexOf(selected).coerceAtLeast(0)
        AppSettings.setTabOrder(app, newOrder.map { it.key })
    }

    fun selectPage(index: Int) {
        if (index !in pages.indices) return
        if (selectedPageIndex == index) {
            scrollToTopRequest++
        } else {
            selectedPageIndex = index
        }
    }

    fun updateSearchQuery(query: String) {
        searchQuery = query
        searchDebounce?.cancel()
        searchDebounce = viewModelScope.launch {
            delay(SEARCH_DEBOUNCE_MS)
            val corpus = allMessagesForSearch
            val corpusVersion = searchCorpusVersion
            val results = searchResultsFor(query, corpus)
            if (searchQuery == query && searchCorpusVersion == corpusVersion) searchResults = results
        }
    }

    fun enterSearchMode() {
        searchMode = true
        loadAllMessagesForSearch()
    }

    fun exitSearchMode() {
        searchMode = false
        searchDebounce?.cancel()
        searchQuery = ""
        searchResults = emptyList()
    }

    private fun loadAllItemsForAllTab() {
        val threadsById = byConversation(allThreads)
        allTabLoad?.cancel()
        allTabLoad = viewModelScope.launch {
            val all = withContext(Dispatchers.IO) {
                queryAllMessagesForSearch(threadsById).sortedByDescending { it.date }
            }
            allTabMessages = all
            allTabItems = if (unreadOnly) all.filter { item -> item.isUnread } else all
            pruneSelection()
        }
    }

    /** Newest first; ids are numbers from our own storage, so they go straight into the selection. */
    private fun loadStarred(threads: List<ThreadItem>, blocked: Set<Long>): List<SearchResultItem> {
        StarredMessages.prune(app)
        val ids = StarredMessages.ids(app)
        if (ids.isEmpty()) return emptyList()
        return queryAllMessagesForSearch(byConversation(threads), "_id IN (${ids.joinToString(",")})", blocked)
    }

    private fun loadAllMessagesForSearch() {
        val threadsById = byConversation(allThreads)
        searchLoad?.cancel()
        searchLoad = viewModelScope.launch {
            val (messages, ordered) = withContext(Dispatchers.IO) {
                val loaded = queryAllMessagesForSearch(threadsById)
                loaded to loaded.sortedByDescending { it.date }
            }
            allMessagesForSearch = messages
            searchCorpusVersion++
            // While search is open one provider scan feeds both the search corpus and the All tab.
            if (pages.any { it is InboxPage.All }) {
                allTabMessages = ordered
                allTabItems = if (unreadOnly) ordered.filter { it.isUnread } else ordered
                pruneSelection()
            }
            val query = searchQuery
            val corpusVersion = searchCorpusVersion
            val results = searchResultsFor(query, messages)
            if (searchQuery == query && searchCorpusVersion == corpusVersion) searchResults = results
        }
    }

    /**
     * Loads are coalesced: never two at once, and a request arriving mid-load triggers exactly
     * one more pass afterwards, so the newest provider state always wins. A rule changed by another
     * screen mid-load also triggers one more pass, so the result never overwrites that change.
     */
    fun reload() {
        reloadCount++
        if (inboxLoad?.isActive == true) {
            inboxReloadPending = true
            return
        }
        inboxLoad = viewModelScope.launch {
            do {
                inboxReloadPending = false
                val fetched = withContext(Dispatchers.IO) {
                    val ruleVersion = SenderRules.version
                    Trash.purge(app)
                    val (blocked, visible) = loadSmsThreads().partition { SenderRule.BLOCKED in it.rules }
                    val blockedIds = blocked.mapTo(HashSet()) { it.threadId }
                    // Stable, so pinned conversations keep newest first among themselves
                    val rows = if (SenderGroups.enabled(app)) groupBySender(visible) else visible
                    val enrichedThreads = rows.sortedByDescending { SenderRule.PINNED in it.rules }.map { t ->
                        val hit = ContactDirectory.resolve(app, t.nameOrAddress)?.takeIf(ContactInfo::hasAny)
                        // No contact: a bundled brand logo (verified DLT owner) fills the avatar.
                        hit?.let { t.copy(contactName = it.name, contactPhotoUri = it.photoUri, contactLookupUri = it.lookupUri) }
                            ?: t.copy(contactPhotoUri = SenderBrands.logoUri(app, t.nameOrAddress))
                    }
                    val enrichedOtp = loadOtpMessages(blockedIds).map { item ->
                        val hit = ContactDirectory.resolve(app, item.address)?.takeIf(ContactInfo::hasAny)
                        hit?.let { item.copy(contactName = it.name, contactPhotoUri = it.photoUri, contactLookupUri = it.lookupUri) }
                            ?: item.copy(contactPhotoUri = SenderBrands.logoUri(app, item.address))
                    }
                    val match = SenderRules.matcher(app)
                    val blockedKeys = SenderRules.senders(app, SenderRule.BLOCKED).mapTo(HashSet(), match)
                    LoadedInbox(
                        ruleVersion = ruleVersion,
                        threads = enrichedThreads,
                        otpMessages = enrichedOtp,
                        starredItems = loadStarred(enrichedThreads, blockedIds),
                        blockedThreadIds = blockedIds,
                        blockedKeys = blockedKeys,
                    )
                }
                if (SenderRules.version != fetched.ruleVersion) {
                    // A pin/mute/block landed while we were reading: load once more against the new rules.
                    inboxReloadPending = true
                    continue
                }
                allThreads = fetched.threads
                otpMessages = fetched.otpMessages
                starredItems = fetched.starredItems
                blockedThreadIds = fetched.blockedThreadIds
                loadedBlockedKeys = fetched.blockedKeys
                appliedRuleVersion = fetched.ruleVersion
                loaded = true
                updatePagerContent()
            } while (inboxReloadPending)
        }
    }

    private fun updatePagerContent() {
        pruneSelection()
        // With search open, loading the search corpus also refreshes the All tab, so scan once.
        if (pages.any { it is InboxPage.All } && !searchMode) loadAllItemsForAllTab()
        // Search keeps its own snapshot; refresh it so read state and new messages show on return.
        if (searchMode) loadAllMessagesForSearch()
        updateSelectionUi()
    }

    private fun getInitialPageIndexForTab(defaultTab: AppSettings.DefaultTab): Int {
        return when (defaultTab) {
            AppSettings.DefaultTab.OTP -> {
                pages.indexOfFirst { it is InboxPage.Otp }.takeIf { it >= 0 } ?: 0
            }
            AppSettings.DefaultTab.PERSONAL -> {
                pages.indexOfFirst { page ->
                    page is InboxPage.CategoryPage && page.category == MessageCategory.PERSONAL
                }.takeIf { it >= 0 } ?: 0
            }
            AppSettings.DefaultTab.TRANSACTIONAL -> {
                pages.indexOfFirst { page ->
                    page is InboxPage.CategoryPage && page.category == MessageCategory.TRANSACTIONAL
                }.takeIf { it >= 0 } ?: 0
            }
            AppSettings.DefaultTab.SERVICE -> {
                pages.indexOfFirst { page ->
                    page is InboxPage.CategoryPage && page.category == MessageCategory.SERVICE
                }.takeIf { it >= 0 } ?: 0
            }
            AppSettings.DefaultTab.PROMOTIONAL -> {
                pages.indexOfFirst { page ->
                    page is InboxPage.CategoryPage && page.category == MessageCategory.PROMOTIONAL
                }.takeIf { it >= 0 } ?: 0
            }
            AppSettings.DefaultTab.GOVERNMENT -> {
                pages.indexOfFirst { page ->
                    page is InboxPage.CategoryPage && page.category == MessageCategory.GOVERNMENT
                }.takeIf { it >= 0 } ?: 0
            }
            AppSettings.DefaultTab.ALL -> {
                pages.indexOfFirst { it is InboxPage.All }.takeIf { it >= 0 } ?: 0
            }
        }
    }

    private fun buildPagerPages(allTabEnabled: Boolean): List<InboxPage> {
        val base = listOf(InboxPage.Otp) + categories.map { InboxPage.CategoryPage(it) } + InboxPage.Starred
        return orderPages(if (allTabEnabled) listOf(InboxPage.All) + base else base, AppSettings.getTabOrder(app))
    }

    private fun selectionCount(): Int = selectedThreadIds.size + selectedMessageIds.size

    private companion object {
        const val SEARCH_DEBOUNCE_MS = 300L
        const val TAG = "InboxViewModel"
    }
}
