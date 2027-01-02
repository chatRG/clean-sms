package com.cleanersms

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class InboxMutationsTest {
    private val match = { address: String -> address }

    private fun thread(
        id: Long,
        address: String = "sender$id",
        date: Long = id,
        rules: Set<SenderRule> = emptySet(),
        contactName: String? = null,
        contactPhotoUri: String? = null,
        contactLookupUri: String? = null,
        threadIds: List<Long> = listOf(id),
        category: MessageCategory = MessageCategory.UNKNOWN,
        unreadCount: Int = 0,
    ) = ThreadItem(
        threadId = id,
        nameOrAddress = address,
        date = date,
        snippet = "snippet $id",
        contactName = contactName,
        contactPhotoUri = contactPhotoUri,
        contactLookupUri = contactLookupUri,
        category = category,
        unreadCount = unreadCount,
        rules = rules,
        threadIds = threadIds,
    )

    private fun otp(messageId: Long, threadId: Long = messageId) = OtpMessageItem(
        messageId = messageId,
        threadId = threadId,
        address = "sender$threadId",
        body = "Your OTP is 123456",
        date = messageId,
        otpCode = "123456",
        contactPhotoUri = "android.resource://com.cleanersms/drawable/brand_hdfc_bank",
        isRead = false,
    )

    private fun item(messageId: Long, threadId: Long = messageId, unread: Boolean = true) = SearchResultItem(
        messageId = messageId,
        threadId = threadId,
        sender = "sender$threadId",
        senderDisplay = null,
        body = "body $messageId",
        date = messageId,
        contactPhotoUri = "android.resource://com.cleanersms/drawable/brand_hdfc_bank",
        contactLookupUri = null,
        category = MessageCategory.TRANSACTIONAL,
        isUnread = unread,
    )

    @Test
    fun blockingRemovesTheRowAndItsMessagesAndRemembersItsThreads() {
        val snapshot = InboxMutations.Snapshot(
            threads = listOf(thread(1), thread(2, threadIds = listOf(2, 22))),
            otpMessages = listOf(otp(10, threadId = 1), otp(20, threadId = 2)),
            allTabItems = listOf(item(10, 1), item(20, 2), item(30, 3)),
            allTabMessages = listOf(item(10, 1), item(20, 2), item(30, 3)),
            starredItems = listOf(item(20, 2), item(30, 3)),
            blockedThreadIds = emptySet(),
        )

        val blocked = InboxMutations.applyRule(snapshot, SenderRule.BLOCKED, on = true, match = match, addresses = setOf("sender2"))

        assertEquals(listOf(1L), blocked.threads.map { it.threadId })
        assertEquals(listOf(10L), blocked.otpMessages.map { it.messageId })
        assertEquals(listOf(10L, 30L), blocked.allTabItems.map { it.messageId })
        assertEquals(listOf(10L, 30L), blocked.allTabMessages!!.map { it.messageId })
        assertEquals(listOf(30L), blocked.starredItems.map { it.messageId })
        assertEquals(setOf(2L, 22L), blocked.blockedThreadIds)
    }

    @Test
    fun pinningMovesTheRowToTheTopAndUnpinningRestoresDateOrder() {
        val snapshot = InboxMutations.Snapshot(threads = listOf(thread(1, date = 300), thread(2, date = 200), thread(3, date = 100)))

        val pinned = InboxMutations.applyRule(snapshot, SenderRule.PINNED, on = true, match = match, addresses = setOf("sender3"))
        assertEquals(setOf(SenderRule.PINNED), pinned.threads.first().rules)
        assertEquals(listOf(3L, 1L, 2L), pinned.threads.map { it.threadId })

        val unpinned = InboxMutations.applyRule(pinned, SenderRule.PINNED, on = false, match = match, addresses = setOf("sender3"))
        assertTrue(unpinned.threads.first { it.threadId == 3L }.rules.isEmpty())
        assertEquals(listOf(1L, 2L, 3L), unpinned.threads.map { it.threadId })
    }

    @Test
    fun mutingChangesRulesInPlaceAndLeavesTheOrderAlone() {
        val snapshot = InboxMutations.Snapshot(threads = listOf(thread(1, date = 300), thread(2, date = 200)))

        val muted = InboxMutations.applyRule(snapshot, SenderRule.MUTED, on = true, match = match, addresses = setOf("sender1"))
        assertEquals(listOf(1L, 2L), muted.threads.map { it.threadId })
        assertEquals(setOf(SenderRule.MUTED), muted.threads.first().rules)
        assertTrue(muted.threads.last().rules.isEmpty())

        val unmuted = InboxMutations.applyRule(muted, SenderRule.MUTED, on = false, match = match, addresses = setOf("sender1"))
        assertTrue(unmuted.threads.first().rules.isEmpty())
    }

    @Test
    fun blockingWithGroupingMatchesTheWholeSender() {
        val snapshot = InboxMutations.Snapshot(
            threads = listOf(thread(1, address = "VM-BANK-T"), thread(2, address = "JD-BANK-T"), thread(3, address = "OTHER-S")),
        )
        val groupKey = { address: String -> if (address.endsWith("BANK-T")) "BANK-T" else address }

        val blocked = InboxMutations.applyRule(snapshot, SenderRule.BLOCKED, on = true, match = groupKey, addresses = setOf("VM-BANK-T"))

        assertEquals(listOf(3L), blocked.threads.map { it.threadId })
        assertEquals(setOf(1L, 2L), blocked.blockedThreadIds)
    }

    @Test
    fun resyncPicksUpRulesChangedOnAnotherScreen() {
        val snapshot = InboxMutations.Snapshot(
            threads = listOf(thread(1, date = 300), thread(2, date = 200), thread(3, date = 100)),
            otpMessages = listOf(otp(20, threadId = 2)),
            allTabItems = listOf(item(20, 2), item(30, 3)),
        )
        val rules: Map<String, Set<SenderRule>> = mapOf(
            "sender2" to setOf(SenderRule.BLOCKED),
            "sender3" to setOf(SenderRule.PINNED, SenderRule.MUTED),
        )

        val synced = InboxMutations.resyncRules(snapshot) { rules[it].orEmpty() }

        assertEquals(listOf(3L, 1L), synced.threads.map { it.threadId })
        assertEquals(setOf(SenderRule.PINNED, SenderRule.MUTED), synced.threads.first().rules)
        assertTrue(synced.otpMessages.isEmpty())
        assertEquals(listOf(30L), synced.allTabItems.map { it.messageId })
        assertEquals(setOf(2L), synced.blockedThreadIds)
    }

    @Test
    fun unblockingIsFlaggedAsNeedingAReload() {
        assertTrue(InboxMutations.hasBlockedRuleRemoved(setOf("A", "B"), setOf("A")))
        assertFalse(InboxMutations.hasBlockedRuleRemoved(setOf("A"), setOf("A", "B")))
        assertFalse(InboxMutations.hasBlockedRuleRemoved(emptySet(), setOf("A")))
        assertFalse(InboxMutations.hasBlockedRuleRemoved(setOf("A"), setOf("A")))
    }

    @Test
    fun logosToggleOnlyTouchesRowsWithoutContacts() {
        val logo = { address: String -> "android.resource://com.cleanersms/drawable/brand_$address" }
        val noLogo = InboxMutations.Snapshot(
            threads = listOf(
                thread(1, address = "VM-HDFCBK-T", contactName = "Asha", contactPhotoUri = "content://contacts/1/photo", contactLookupUri = "content://contacts/lookup/1"),
                thread(2, address = "VM-ICICIB-T"),
            ),
            otpMessages = listOf(otp(20, threadId = 2)),
            allTabItems = listOf(item(20, 2), item(30, 2)),
            allTabMessages = listOf(item(20, 2), item(30, 2)),
        )

        val shown = InboxMutations.applyShowSenderLogos(noLogo, enabled = true, logoUri = logo)
        assertEquals("content://contacts/1/photo", shown.threads.first().contactPhotoUri)
        assertEquals(logo("VM-ICICIB-T"), shown.threads.last().contactPhotoUri)
        assertEquals(logo("sender2"), shown.otpMessages.single().contactPhotoUri)
        assertTrue(shown.allTabItems.all { it.contactPhotoUri == logo("VM-ICICIB-T") })

        val hidden = InboxMutations.applyShowSenderLogos(shown, enabled = false, logoUri = logo)
        assertEquals("content://contacts/1/photo", hidden.threads.first().contactPhotoUri)
        assertNull(hidden.threads.last().contactPhotoUri)
        assertNull(hidden.otpMessages.single().contactPhotoUri)
        assertTrue(hidden.allTabItems.all { it.contactPhotoUri == null })
        assertTrue(hidden.allTabMessages!!.all { it.contactPhotoUri == null })
    }

    @Test
    fun logoToggleUpdatesMessageListsByThread() {
        val logo = { address: String -> "android.resource://com.cleanersms/drawable/brand_$address" }
        val threads = listOf(thread(1, address = "VM-ICICIB-T"))
        val items = listOf(item(10, threadId = 1))

        val shown = InboxMutations.applyShowSenderLogosToItems(items, threads, enabled = true, logoUri = logo)
        assertEquals(logo("VM-ICICIB-T"), shown.single().contactPhotoUri)

        val hidden = InboxMutations.applyShowSenderLogosToItems(shown, threads, enabled = false, logoUri = logo)
        assertNull(hidden.single().contactPhotoUri)
    }

    @Test
    fun markReadAndUnreadUpdateRowsAndMessages() {
        val snapshot = InboxMutations.Snapshot(
            threads = listOf(thread(1).copy(unreadCount = 2), thread(2).copy(markedUnread = true)),
            otpMessages = listOf(otp(10, threadId = 1)),
            allTabItems = listOf(item(10, 1), item(20, 2)),
            allTabMessages = listOf(item(10, 1), item(20, 2)),
            starredItems = listOf(item(40, 3)),
        )

        val read = InboxMutations.markRead(snapshot, threadIds = setOf(1L), messageIds = setOf(20L))
        assertFalse(read.threads.first().hasUnread)
        assertTrue(read.otpMessages.single().isRead)
        assertFalse(read.allTabItems.first { it.messageId == 20L }.isUnread)
        assertFalse(read.allTabMessages!!.first { it.messageId == 20L }.isUnread)
        assertTrue(read.starredItems.single().isUnread) // thread 2 stays unread unless its thread is chosen

        val unread = InboxMutations.markUnread(read, threadIds = setOf(1L), messageIds = setOf(10L))
        assertTrue(unread.threads.first().markedUnread)
        assertEquals(0, unread.threads.first().unreadCount)
        assertTrue(unread.otpMessages.single().isUnread)
        assertTrue(unread.allTabItems.first().isUnread)
    }

    @Test
    fun deleteTakesConversationsAndSingleMessagesOffEveryList() {
        val snapshot = InboxMutations.Snapshot(
            threads = listOf(thread(1), thread(2, threadIds = listOf(2, 22)), thread(3)),
            otpMessages = listOf(otp(10, threadId = 1), otp(20, threadId = 2)),
            allTabItems = listOf(item(10, 1), item(20, 22), item(30, 3)),
            allTabMessages = listOf(item(10, 1), item(20, 22), item(30, 3)),
            starredItems = listOf(item(30, 3)),
        )

        val deleted = InboxMutations.delete(snapshot, threadIds = setOf(1L, 2L, 22L), messageIds = emptySet())

        assertEquals(listOf(3L), deleted.threads.map { it.threadId })
        assertTrue(deleted.otpMessages.isEmpty())
        assertEquals(listOf(30L), deleted.allTabItems.map { it.messageId })
        assertEquals(listOf(30L), deleted.allTabMessages!!.map { it.messageId })
        assertEquals(listOf(30L), deleted.starredItems.map { it.messageId })
    }

    @Test
    fun regroupingInMemoryMatchesAGroupedReloadAndBack() {
        val base = listOf(
            thread(9, address = "VM-BANK-T", date = 300, category = MessageCategory.TRANSACTIONAL, contactName = "Asha", contactPhotoUri = "content://contacts/1/photo", contactLookupUri = "content://contacts/lookup/1", unreadCount = 1),
            thread(7, address = "JD-BANK-T", date = 200, category = MessageCategory.TRANSACTIONAL, unreadCount = 2),
            thread(8, address = "JD-BANK-S", date = 100, category = MessageCategory.SERVICE),
            thread(5, address = "+919****3210", date = 50, category = MessageCategory.PERSONAL),
        )
        val snapshot = InboxMutations.Snapshot(
            threads = base,
            otpMessages = listOf(otp(90, 9), otp(20, 2)),
            allTabItems = listOf(item(90, 9), item(70, 7), item(50, 5)),
            allTabMessages = listOf(item(90, 9), item(70, 7), item(50, 5)),
            starredItems = listOf(item(70, 7)),
        )
        val noRules = { _: String -> emptySet<SenderRule>() }

        val grouped = InboxMutations.regroup(snapshot, base, grouped = true, rulesOf = noRules)!!
        assertEquals(listOf(7L, 8L, 5L), grouped.threads.map { it.threadId })
        val bank = grouped.threads.first()
        assertEquals(listOf(9L, 7L), bank.threadIds)
        assertEquals(listOf("VM-BANK-T", "JD-BANK-T"), bank.addresses)
        assertEquals("BANK", bank.groupName)
        assertEquals("snippet 9", bank.snippet)
        assertEquals(3, bank.unreadCount)
        // Message rows pick up the contact/category of the grouped row that now shows them
        assertEquals("Asha", grouped.allTabMessages!!.first { it.messageId == 70L }.senderDisplay)
        assertEquals("content://contacts/1/photo", grouped.starredItems.single().contactPhotoUri)
        // OTP rows are enriched by their own sender, so they stay as they are
        assertEquals(snapshot.otpMessages, grouped.otpMessages)

        val ungrouped = InboxMutations.regroup(grouped, base, grouped = false, rulesOf = noRules)!!
        assertEquals(base.map { it.threadId }, ungrouped.threads.map { it.threadId })
        assertEquals(base.map { it.threadIds }, ungrouped.threads.map { it.threadIds })
        assertNull(ungrouped.allTabMessages!!.first { it.messageId == 70L }.senderDisplay)
        assertEquals(listOf(90L, 70L, 50L), ungrouped.allTabMessages!!.map { it.messageId })
    }

    @Test
    fun regroupingKeepsPinnedRowsFirstInBothModes() {
        val base = listOf(
            thread(1, address = "VM-BANK-T", date = 300),
            thread(2, address = "OTHER", date = 200),
        )
        val snapshot = InboxMutations.Snapshot(threads = base)
        val pinnedOther = { address: String -> if (address == "OTHER") setOf(SenderRule.PINNED) else emptySet<SenderRule>() }

        val grouped = InboxMutations.regroup(snapshot, base, grouped = true, rulesOf = pinnedOther)!!
        assertEquals(listOf(2L, 1L), grouped.threads.map { it.threadId })
        val ungrouped = InboxMutations.regroup(grouped, base, grouped = false, rulesOf = pinnedOther)!!
        assertEquals(listOf(2L, 1L), ungrouped.threads.map { it.threadId })
    }

    @Test
    fun regroupingFallsBackToReloadWhenTheBlockedSetWouldChange() {
        val base = listOf(
            thread(1, address = "VM-BANK-T", date = 300),
            thread(2, address = "JD-BANK-T", date = 200),
            thread(3, address = "OTHER", date = 100),
        )
        // Loaded ungrouped while only VM-BANK-T was blocked: its row is hidden, the base still has it
        val snapshot = InboxMutations.Snapshot(threads = listOf(base[1], base[2]), blockedThreadIds = setOf(1L))
        val exactRules = { address: String -> if (address == "VM-BANK-T") setOf(SenderRule.BLOCKED) else emptySet<SenderRule>() }
        val same = InboxMutations.regroup(snapshot, base, grouped = false, rulesOf = exactRules)!!
        assertEquals(listOf(2L, 3L), same.threads.map { it.threadId })

        // Grouping widens the block to the whole business, so a hidden conversation needs the provider
        val groupedRules = { address: String -> if (address.endsWith("BANK-T")) setOf(SenderRule.BLOCKED) else emptySet<SenderRule>() }
        assertNull(InboxMutations.regroup(snapshot, base, grouped = true, rulesOf = groupedRules))
    }

    @Test
    fun undoDeleteMergesRowsAndMessagesBackWithoutDroppingNewerState() {
        val before = InboxMutations.Snapshot(
            threads = listOf(thread(1, date = 300), thread(2, date = 200), thread(3, date = 100)),
            otpMessages = listOf(otp(10, 1), otp(20, 2), otp(30, 3)),
            allTabItems = listOf(item(10, 1), item(20, 2), item(21, 2), item(30, 3)),
            allTabMessages = listOf(item(10, 1), item(20, 2), item(21, 2), item(30, 3)),
            starredItems = listOf(item(30, 3)),
        )
        val deleted = InboxMutations.delete(before, threadIds = setOf(1L), messageIds = setOf(21L))
        // A reload landed after the delete and found a brand-new conversation/new message
        val current = deleted.copy(
            threads = listOf(thread(4, date = 400)) + deleted.threads,
            otpMessages = listOf(otp(40, 4)) + deleted.otpMessages,
            allTabItems = listOf(item(40, 4)) + deleted.allTabItems,
            allTabMessages = listOf(item(40, 4)) + deleted.allTabMessages!!,
        )

        val restored = InboxMutations.restoreDeleted(current, before, threadIds = setOf(1L), messageIds = setOf(21L))

        assertEquals(listOf(4L, 1L, 2L, 3L), restored.threads.map { it.threadId })
        assertEquals(listOf(40L, 30L, 20L, 10L), restored.otpMessages.map { it.messageId })
        assertEquals(listOf(40L, 30L, 21L, 20L, 10L), restored.allTabMessages!!.map { it.messageId })
        assertEquals(restored.allTabMessages, restored.allTabItems)
        assertEquals(listOf(30L), restored.starredItems.map { it.messageId })

        // Applying Undo again is idempotent
        val again = InboxMutations.restoreDeleted(restored, before, threadIds = setOf(1L), messageIds = setOf(21L))
        assertEquals(restored.threads.map { it.threadId }, again.threads.map { it.threadId })
        assertEquals(restored.otpMessages.size, again.otpMessages.size)
        assertEquals(restored.allTabMessages, again.allTabMessages)
    }
}
