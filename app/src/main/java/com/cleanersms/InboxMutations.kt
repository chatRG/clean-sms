package com.cleanersms

/**
 * Pure, in-memory edits to the inbox lists for user actions (pin/mute/block, read state, delete,
 * the sender-logo preference, rule sync). They mirror what a full provider reload would show, so
 * the UI can update on the tap and the prefs/provider write can happen off the main thread.
 */
internal object InboxMutations {
    data class Snapshot(
        val threads: List<ThreadItem> = emptyList(),
        val otpMessages: List<OtpMessageItem> = emptyList(),
        val allTabItems: List<SearchResultItem> = emptyList(),
        /** The unfiltered All-tab list, when loaded, so the unread chip filters in memory. */
        val allTabMessages: List<SearchResultItem>? = null,
        val starredItems: List<SearchResultItem> = emptyList(),
        val blockedThreadIds: Set<Long> = emptySet(),
    )

    /** True when a blocked sender was unblocked: its conversations have to be read back from the provider. */
    fun hasBlockedRuleRemoved(previous: Set<String>, current: Set<String>): Boolean = (previous - current).isNotEmpty()

    /** Pinned rows first, newest first among themselves and the rest, matching a fresh reload. */
    private fun sortVisible(threads: List<ThreadItem>): List<ThreadItem> =
        threads.sortedWith(compareByDescending<ThreadItem> { SenderRule.PINNED in it.rules }.thenByDescending { it.date })

    private fun ThreadItem.withRule(rule: SenderRule, on: Boolean): Set<SenderRule> =
        if (on) rules + rule else rules - rule

    /**
     * Pins, mutes or blocks the conversations of [addresses]. Blocking removes their rows and any
     * listed messages right away (and remembers their thread ids as blocked); unblocking a visible
     * row only updates its rules here because unblocking hidden conversations takes a reload.
     */
    fun applyRule(
        snapshot: Snapshot,
        rule: SenderRule,
        on: Boolean,
        match: (String) -> String,
        addresses: Set<String>,
    ): Snapshot {
        if (addresses.isEmpty()) return snapshot
        val keys = addresses.mapTo(HashSet(), match)
        val affected = snapshot.threads.filter { match(it.nameOrAddress) in keys }
        if (affected.isEmpty()) return snapshot
        val affectedIds = affected.mapTo(HashSet()) { it.threadId }
        if (rule == SenderRule.BLOCKED && on) {
            val removed = HashSet<Long>()
            affected.forEach {
                removed += it.threadIds
                removed += it.threadId
            }
            return Snapshot(
                threads = snapshot.threads.filterNot { it.threadId in affectedIds },
                otpMessages = snapshot.otpMessages.filterNot { it.threadId in removed },
                allTabItems = snapshot.allTabItems.filterNot { it.threadId in removed },
                allTabMessages = snapshot.allTabMessages?.filterNot { it.threadId in removed },
                starredItems = snapshot.starredItems.filterNot { it.threadId in removed },
                blockedThreadIds = snapshot.blockedThreadIds + removed,
            )
        }
        val updated = snapshot.threads.map { thread ->
            if (thread.threadId in affectedIds) thread.copy(rules = thread.withRule(rule, on)) else thread
        }
        return snapshot.copy(threads = if (rule == SenderRule.PINNED) sortVisible(updated) else updated)
    }

    /**
     * Re-reads every loaded conversation's sender rules after a rule change made elsewhere (the
     * thread screen, the Blocked screen). Conversations that became blocked leave the lists;
     * callers handle an unblocked sender with a full reload instead.
     */
    fun resyncRules(snapshot: Snapshot, rulesOf: (String) -> Set<SenderRule>): Snapshot {
        val ruled = snapshot.threads.map { it.copy(rules = rulesOf(it.nameOrAddress)) }
        val blocked = ruled.filter { SenderRule.BLOCKED in it.rules }
        val visible = sortVisible(ruled.filterNot { SenderRule.BLOCKED in it.rules })
        if (blocked.isEmpty()) return snapshot.copy(threads = visible)
        val removed = HashSet<Long>()
        blocked.forEach {
            removed += it.threadIds
            removed += it.threadId
        }
        return Snapshot(
            threads = visible,
            otpMessages = snapshot.otpMessages.filterNot { it.threadId in removed },
            allTabItems = snapshot.allTabItems.filterNot { it.threadId in removed },
            allTabMessages = snapshot.allTabMessages?.filterNot { it.threadId in removed },
            starredItems = snapshot.starredItems.filterNot { it.threadId in removed },
            blockedThreadIds = snapshot.blockedThreadIds + removed,
        )
    }

    /** Recomputes the bundled-brand avatar of every row without contacts, e.g. when the Settings switch flips. */
    fun applyShowSenderLogos(snapshot: Snapshot, enabled: Boolean, logoUri: (String) -> String?): Snapshot {
        val photosByThread = HashMap<Long, String?>()
        val threads = snapshot.threads.map { thread ->
            val photo = photoForThread(thread, enabled, logoUri)
            thread.threadIds.forEach { photosByThread[it] = photo }
            photosByThread[thread.threadId] = photo
            if (photo == thread.contactPhotoUri) thread else thread.copy(contactPhotoUri = photo)
        }
        val otp = snapshot.otpMessages.map { item ->
            val photo = photoFor(item.contactName, item.contactLookupUri, item.contactPhotoUri, item.address, enabled, logoUri)
            if (photo == item.contactPhotoUri) item else item.copy(contactPhotoUri = photo)
        }
        fun updateItems(items: List<SearchResultItem>) = items.map { item ->
            val photo = if (photosByThread.containsKey(item.threadId)) {
                photosByThread[item.threadId]
            } else {
                photoFor(item.senderDisplay, item.contactLookupUri, item.contactPhotoUri, item.sender, enabled, logoUri)
            }
            if (photo == item.contactPhotoUri) item else item.copy(contactPhotoUri = photo)
        }
        return snapshot.copy(
            threads = threads,
            otpMessages = otp,
            allTabItems = updateItems(snapshot.allTabItems),
            allTabMessages = snapshot.allTabMessages?.let { updateItems(it) },
            starredItems = updateItems(snapshot.starredItems),
        )
    }

    /** Same logo refresh for message-shaped lists (search results and the search corpus). */
    fun applyShowSenderLogosToItems(items: List<SearchResultItem>, threads: List<ThreadItem>, enabled: Boolean, logoUri: (String) -> String?): List<SearchResultItem> {
        val photosByThread = HashMap<Long, String?>()
        threads.forEach { thread ->
            val photo = photoForThread(thread, enabled, logoUri)
            thread.threadIds.forEach { photosByThread[it] = photo }
            photosByThread[thread.threadId] = photo
        }
        return items.map { item ->
            val photo = if (photosByThread.containsKey(item.threadId)) {
                photosByThread[item.threadId]
            } else {
                photoFor(item.senderDisplay, item.contactLookupUri, item.contactPhotoUri, item.sender, enabled, logoUri)
            }
            if (photo == item.contactPhotoUri) item else item.copy(contactPhotoUri = photo)
        }
    }

    private fun photoForThread(thread: ThreadItem, enabled: Boolean, logoUri: (String) -> String?): String? =
        photoFor(thread.contactName, thread.contactLookupUri, thread.contactPhotoUri, thread.nameOrAddress, enabled, logoUri)

    private fun photoFor(contactName: String?, contactLookupUri: String?, photoUri: String?, address: String, enabled: Boolean, logoUri: (String) -> String?): String? {
        val isBrandLogo = photoUri != null && photoUri.startsWith("android.resource://")
        val hasContact = contactName != null || !contactLookupUri.isNullOrBlank() || (photoUri != null && !isBrandLogo)
        return when {
            hasContact -> photoUri
            enabled -> logoUri(address)
            else -> null
        }
    }

    /** Clears the unread look on the chosen conversations and messages. */
    fun markRead(snapshot: Snapshot, threadIds: Set<Long>, messageIds: Set<Long>): Snapshot {
        if (threadIds.isEmpty() && messageIds.isEmpty()) return snapshot
        fun threadHit(thread: ThreadItem) = thread.threadId in threadIds || thread.threadIds.any { it in threadIds }
        fun readHit(threadId: Long, messageId: Long) = threadId in threadIds || messageId in messageIds
        return Snapshot(
            threads = snapshot.threads.map { if (threadHit(it)) it.copy(unreadCount = 0, markedUnread = false) else it },
            otpMessages = snapshot.otpMessages.map { if (readHit(it.threadId, it.messageId)) it.copy(isRead = true) else it },
            allTabItems = snapshot.allTabItems.map { if (readHit(it.threadId, it.messageId)) it.copy(isUnread = false) else it },
            allTabMessages = snapshot.allTabMessages?.map { if (readHit(it.threadId, it.messageId)) it.copy(isUnread = false) else it },
            starredItems = snapshot.starredItems.map { if (readHit(it.threadId, it.messageId)) it.copy(isUnread = false) else it },
            blockedThreadIds = snapshot.blockedThreadIds,
        )
    }

    /** Shows the chosen conversations and messages as unread right away. */
    fun markUnread(snapshot: Snapshot, threadIds: Set<Long>, messageIds: Set<Long>): Snapshot {
        if (threadIds.isEmpty() && messageIds.isEmpty()) return snapshot
        fun threadHit(thread: ThreadItem) = thread.threadId in threadIds || thread.threadIds.any { it in threadIds }
        fun unreadHit(threadId: Long, messageId: Long) = threadId in threadIds || messageId in messageIds
        return Snapshot(
            threads = snapshot.threads.map { if (threadHit(it)) it.copy(unreadCount = 0, markedUnread = true) else it },
            otpMessages = snapshot.otpMessages.map { if (unreadHit(it.threadId, it.messageId)) it.copy(isRead = false) else it },
            allTabItems = snapshot.allTabItems.map { if (unreadHit(it.threadId, it.messageId)) it.copy(isUnread = true) else it },
            allTabMessages = snapshot.allTabMessages?.map { if (unreadHit(it.threadId, it.messageId)) it.copy(isUnread = true) else it },
            starredItems = snapshot.starredItems.map { if (unreadHit(it.threadId, it.messageId)) it.copy(isUnread = true) else it },
            blockedThreadIds = snapshot.blockedThreadIds,
        )
    }

    /** Takes the deleted conversations and messages off the lists before the provider write finishes. */
    fun delete(snapshot: Snapshot, threadIds: Set<Long>, messageIds: Set<Long>): Snapshot {
        if (threadIds.isEmpty() && messageIds.isEmpty()) return snapshot
        fun threadDeleted(thread: ThreadItem) = thread.threadId in threadIds || thread.threadIds.any { it in threadIds }
        fun messageDeleted(threadId: Long, messageId: Long) = threadId in threadIds || messageId in messageIds
        return Snapshot(
            threads = snapshot.threads.filterNot(::threadDeleted),
            otpMessages = snapshot.otpMessages.filterNot { messageDeleted(it.threadId, it.messageId) },
            allTabItems = snapshot.allTabItems.filterNot { messageDeleted(it.threadId, it.messageId) },
            allTabMessages = snapshot.allTabMessages?.filterNot { messageDeleted(it.threadId, it.messageId) },
            starredItems = snapshot.starredItems.filterNot { messageDeleted(it.threadId, it.messageId) },
            blockedThreadIds = snapshot.blockedThreadIds,
        )
    }
}
