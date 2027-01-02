package com.cleanersms

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.performCustomAccessibilityActionWithLabel
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.cleanersms.ui.inbox.InboxPage
import com.cleanersms.ui.inbox.InboxScreen
import com.cleanersms.ui.inbox.MainInboxTestTags
import com.cleanersms.ui.theme.CleanSmsTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class InboxScreenTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun selectionShowsTheHeaderWithCountAndAWayOutThenRestoresTheInbox() {
        val pages = listOf(InboxPage.CategoryPage(MessageCategory.PERSONAL))
        val thread = ThreadItem(10, "+919876543210", 3, "Call me", contactName = "Mom", category = MessageCategory.PERSONAL)
        var selecting by mutableStateOf(false)
        composeRule.setContent {
            CleanSmsTheme {
                InboxScreen(
                    pages = pages, selectedPageIndex = 0, scrollToTopRequest = 0,
                    allThreads = listOf(thread), otpMessages = emptyList(), allItems = emptyList(), starredItems = emptyList(),
                    searchResults = emptyList(), searchMode = false, searchQuery = "", unreadOnly = false,
                    selectionMode = selecting, selectedThreadIds = if (selecting) setOf(10L) else emptySet(), selectedMessageIds = emptySet(),
                    promoMuted = false, permissionRequired = false, showDeleteDialog = false,
                    onPageSelected = {}, onSearchModeChange = {}, onSearchQueryChange = {}, onUnreadOnlyChange = {},
                    onOpenStats = {}, onOpenSettings = {}, onNewMessage = {},
                    onThreadClick = {}, onThreadAvatarClick = {}, onThreadLongClick = {},
                    onOtpClick = {}, onOtpAvatarClick = {}, onOtpLongClick = {}, onCopyOtp = {}, onMessageClick = {},
                    onSelectAll = {}, onMarkAsRead = {}, onDeleteRequest = {}, onDeleteConfirm = {}, onDeleteDismiss = {},
                    onExitSelection = { selecting = false },
                )
            }
        }
        // The Messages title leads the default page; selection swaps it for the header.
        composeRule.onNodeWithTag(MainInboxTestTags.HEADER).assertDoesNotExist()
        composeRule.onNodeWithTag(MainInboxTestTags.TITLE).assertIsDisplayed()
        composeRule.onNodeWithTag(MainInboxTestTags.TABS).assertIsDisplayed()
        composeRule.onNodeWithTag(MainInboxTestTags.thread(10)).assertIsDisplayed()

        selecting = true
        composeRule.onNodeWithTag(MainInboxTestTags.TITLE).assertDoesNotExist()
        composeRule.onNodeWithTag(MainInboxTestTags.HEADER).assertIsDisplayed()
        composeRule.onNodeWithText("1 selected").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Exit selection").assertIsDisplayed().performClick()

        composeRule.onNodeWithTag(MainInboxTestTags.HEADER).assertDoesNotExist()
        composeRule.onNodeWithTag(MainInboxTestTags.TITLE).assertIsDisplayed()
        composeRule.onNodeWithTag(MainInboxTestTags.TABS).assertIsDisplayed()
        composeRule.onNodeWithTag(MainInboxTestTags.thread(10)).assertIsDisplayed()
    }

    @Test
    fun emptyTabsSayWhyTheyAreEmptyButNotWhileLoading() {
        val read = ThreadItem(10, "+919876543210", 3, "Call me", contactName = "Mom", category = MessageCategory.PERSONAL)
        var page by mutableStateOf<InboxPage>(InboxPage.CategoryPage(MessageCategory.PERSONAL))
        var threads by mutableStateOf(emptyList<ThreadItem>())
        var unread by mutableStateOf(false)
        var loaded by mutableStateOf(false)
        composeRule.setContent {
            CleanSmsTheme {
                InboxScreen(
                    pages = listOf(page), selectedPageIndex = 0, scrollToTopRequest = 0,
                    allThreads = threads, otpMessages = emptyList(), allItems = emptyList(), starredItems = emptyList(),
                    searchResults = emptyList(), searchMode = false, searchQuery = "", unreadOnly = unread,
                    selectionMode = false, selectedThreadIds = emptySet(), selectedMessageIds = emptySet(),
                    promoMuted = false, permissionRequired = false, showDeleteDialog = false,
                    onPageSelected = {}, onSearchModeChange = {}, onSearchQueryChange = {}, onUnreadOnlyChange = {},
                    onOpenStats = {}, onOpenSettings = {}, onNewMessage = {},
                    onThreadClick = {}, onThreadAvatarClick = {}, onThreadLongClick = {},
                    onOtpClick = {}, onOtpAvatarClick = {}, onOtpLongClick = {}, onCopyOtp = {}, onMessageClick = {},
                    onSelectAll = {}, onMarkAsRead = {}, onDeleteRequest = {}, onDeleteConfirm = {}, onDeleteDismiss = {},
                    loaded = loaded,
                )
            }
        }
        val empty = composeRule.onNodeWithTag(MainInboxTestTags.EMPTY)
        empty.assertDoesNotExist()
        // The page title is in place even before the first load finishes.
        composeRule.onNodeWithTag(MainInboxTestTags.TITLE).assertIsDisplayed()

        loaded = true
        composeRule.onNodeWithText("No messages here", substring = true).assertIsDisplayed()
        threads = listOf(read)
        empty.assertDoesNotExist()
        unread = true
        composeRule.onNodeWithText("All caught up", substring = true).assertIsDisplayed()

        // The All tab's messages arrive after the threads: not empty, just not here yet
        unread = false
        page = InboxPage.All
        empty.assertDoesNotExist()
        threads = emptyList()
        composeRule.onNodeWithText("clutter-free inbox", substring = true).assertIsDisplayed()

        page = InboxPage.Starred
        composeRule.onNodeWithText("Keep the good ones close", substring = true).assertIsDisplayed()
    }

    @Test
    fun allOtpAndCategoryPagesRenderTheirOwnRowsAndActions() {
        val pages = listOf(InboxPage.All, InboxPage.Otp, InboxPage.CategoryPage(MessageCategory.PERSONAL))
        val thread = ThreadItem(10, "+919876543210", 3, "Call me", contactName = "Mom", category = MessageCategory.PERSONAL, unreadCount = 2, hasSpam = true)
        val busyThread = ThreadItem(11, "+919800000000", 1, "Lots", category = MessageCategory.PERSONAL, unreadCount = 12)
        val otp = OtpMessageItem(20, 20, "VK-GOOGLE-T", "Your OTP is 892341", 2, "892341", isRead = false)
        val all = SearchResultItem(30, 30, "VM-BANK-T", null, "Rs.500 credited", 1, null, null, MessageCategory.TRANSACTIONAL, isUnread = true)
        var selectedPage by mutableIntStateOf(0)
        var copied = ""
        composeRule.setContent {
            CleanSmsTheme {
                InboxScreen(
                    pages = pages,
                    selectedPageIndex = selectedPage,
                    scrollToTopRequest = 0,
                    allThreads = listOf(thread, busyThread),
                    otpMessages = listOf(otp),
                    allItems = listOf(all),
                    starredItems = emptyList(),
                    searchResults = emptyList(),
                    searchMode = false,
                    searchQuery = "",
                    unreadOnly = false,
                    selectionMode = false,
                    selectedThreadIds = emptySet(),
                    selectedMessageIds = emptySet(),
                    promoMuted = false,
                    permissionRequired = false,
                    showDeleteDialog = false,
                    onPageSelected = { selectedPage = it },
                    onSearchModeChange = {},
                    onSearchQueryChange = {},
                    onUnreadOnlyChange = {},
                    onOpenStats = {},
                    onOpenSettings = {},
                    onNewMessage = {},
                    onThreadClick = {},
                    onThreadAvatarClick = {},
                    onThreadLongClick = {},
                    onOtpClick = {},
                    onOtpAvatarClick = {},
                    onOtpLongClick = {},
                    onCopyOtp = { copied = it },
                    onMessageClick = {},
                    onSelectAll = {},
                    onMarkAsRead = {},
                    onDeleteRequest = {},
                    onDeleteConfirm = {},
                    onDeleteDismiss = {},
                )
            }
        }

        composeRule.onNodeWithTag(MainInboxTestTags.tab(0)).assertIsSelected()
        // The Messages title leads the screen; below it the tabs start 20dp in
        composeRule.onNodeWithTag(MainInboxTestTags.TITLE).assertIsDisplayed().assertTextEquals("Messages")
        assertEquals(20f, composeRule.onNodeWithText("All", useUnmergedTree = true).getBoundsInRoot().left.value, 0.5f)
        composeRule.onNodeWithTag(MainInboxTestTags.message(30)).assertIsDisplayed()
        composeRule.onNodeWithTag(MainInboxTestTags.tabUnread(0), useUnmergedTree = true).assertDoesNotExist()

        composeRule.onNodeWithTag(MainInboxTestTags.tab(1)).performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag(MainInboxTestTags.tab(1)).assertIsSelected()
        // The unread dot only appears on tabs that are not the one you are looking at
        composeRule.onNodeWithTag(MainInboxTestTags.tabUnread(0), useUnmergedTree = true).assertExists()
        composeRule.onNodeWithTag(MainInboxTestTags.otpCode(20)).assertIsDisplayed().performClick()
        composeRule.runOnIdle { assertEquals("892341", copied) }

        composeRule.onNodeWithTag(MainInboxTestTags.tab(2)).performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag(MainInboxTestTags.tab(2)).assertIsSelected()
        composeRule.onNodeWithTag(MainInboxTestTags.thread(10)).assertIsDisplayed()
        composeRule.onNodeWithTag(MainInboxTestTags.unreadBadge(10), useUnmergedTree = true).assertIsDisplayed()
        // M3 badge: one digit is a circle, two digits stretch into a pill.
        composeRule.onNodeWithTag(MainInboxTestTags.unreadBadge(10), useUnmergedTree = true).getBoundsInRoot().let {
            assertEquals((it.right - it.left).value, (it.bottom - it.top).value, 0.5f)
        }
        composeRule.onNodeWithTag(MainInboxTestTags.unreadBadge(11), useUnmergedTree = true).getBoundsInRoot().let {
            assertTrue((it.right - it.left) > (it.bottom - it.top))
        }
        // Badge sits on the sender line, right after the name (above the snippet, left of the time).
        val badge = composeRule.onNodeWithTag(MainInboxTestTags.unreadBadge(10), useUnmergedTree = true).getBoundsInRoot()
        val name = composeRule.onNodeWithText("Mom", useUnmergedTree = true).getBoundsInRoot()
        val snippet = composeRule.onNodeWithText("Call me", useUnmergedTree = true).getBoundsInRoot()
        assertTrue(badge.left >= name.right)
        assertTrue(badge.bottom <= snippet.top)
        composeRule.onNodeWithContentDescription("Contains spam").assertIsDisplayed()
    }

    @Test
    fun tabsCountTheirConversationsAndOnlyUnreadOnesWhenFiltered() {
        fun thread(id: Long, unread: Int = 0) = ThreadItem(id, "+91980000$id", id, "Hi", category = MessageCategory.PERSONAL, unreadCount = unread)
        fun starred(id: Long, unread: Boolean) = SearchResultItem(id, id, "VM-BANK-T", null, "Hi", id, null, null, MessageCategory.TRANSACTIONAL, isUnread = unread)
        var threads by mutableStateOf((1L..3L).map { thread(it) } + thread(4, unread = 5))
        var unreadOnly by mutableStateOf(false)
        composeRule.setContent {
            CleanSmsTheme {
                InboxScreen(
                    pages = listOf(InboxPage.All, otpPage, personalPage, transactionsPage, InboxPage.Starred),
                    selectedPageIndex = 0, scrollToTopRequest = 0,
                    allThreads = threads, allItems = emptyList(),
                    otpMessages = listOf(
                        OtpMessageItem(20, 20, "VK-GOOGLE-T", "OTP 892341", 2, "892341", isRead = false),
                        OtpMessageItem(21, 20, "VK-GOOGLE-T", "OTP 892342", 1, "892342"),
                    ),
                    starredItems = listOf(starred(30, true), starred(31, false), starred(32, false)),
                    searchResults = emptyList(), searchMode = false, searchQuery = "", unreadOnly = unreadOnly,
                    selectionMode = false, selectedThreadIds = emptySet(), selectedMessageIds = emptySet(),
                    promoMuted = false, permissionRequired = false, showDeleteDialog = false,
                    onPageSelected = {}, onSearchModeChange = {}, onSearchQueryChange = {}, onUnreadOnlyChange = {},
                    onOpenStats = {}, onOpenSettings = {}, onNewMessage = {}, onThreadClick = {}, onThreadAvatarClick = {},
                    onThreadLongClick = {}, onOtpClick = {}, onOtpAvatarClick = {}, onOtpLongClick = {}, onCopyOtp = {},
                    onMessageClick = {}, onSelectAll = {}, onMarkAsRead = {}, onDeleteRequest = {}, onDeleteConfirm = {},
                    onDeleteDismiss = {},
                )
            }
        }
        // null: an empty tab shows no number
        fun assertCounts(vararg counts: String?) = counts.forEachIndexed { index, count ->
            val node = composeRule.onNodeWithTag(MainInboxTestTags.tabCount(index), useUnmergedTree = true)
            if (count == null) node.assertDoesNotExist() else node.assertTextEquals(count)
        }

        assertCounts("4", "2", "4", null, "3")
        unreadOnly = true
        assertCounts("1", "1", "1", null, "1")
        unreadOnly = false
        threads = (1L..1000L).map { thread(it) }
        assertCounts("999+", "2", "999+", null, "3")
    }

    @Test
    fun searchModeShowsTheUnreadChipAndResultsWithoutATopSearchField() {
        val result = SearchResultItem(40, 40, "+919****3210", "Mom", "Hi there", 4, null, null, MessageCategory.PERSONAL, isUnread = true)
        var unreadOnly by mutableStateOf(false)
        composeRule.setContent {
            CleanSmsTheme {
                InboxScreen(
                    pages = listOf(InboxPage.CategoryPage(MessageCategory.PERSONAL)),
                    selectedPageIndex = 0, scrollToTopRequest = 0,
                    allThreads = emptyList(), otpMessages = emptyList(), allItems = emptyList(), starredItems = emptyList(),
                    searchResults = listOf(result), searchMode = true, searchQuery = "hi", unreadOnly = unreadOnly,
                    selectionMode = false, selectedThreadIds = emptySet(), selectedMessageIds = emptySet(),
                    promoMuted = false, permissionRequired = false, showDeleteDialog = false,
                    onPageSelected = {}, onSearchModeChange = {}, onSearchQueryChange = {}, onUnreadOnlyChange = { unreadOnly = it },
                    onOpenStats = {}, onOpenSettings = {}, onNewMessage = {},
                    onThreadClick = {}, onThreadAvatarClick = {}, onThreadLongClick = {},
                    onOtpClick = {}, onOtpAvatarClick = {}, onOtpLongClick = {}, onCopyOtp = {}, onMessageClick = {},
                    onSelectAll = {}, onMarkAsRead = {}, onDeleteRequest = {}, onDeleteConfirm = {}, onDeleteDismiss = {},
                )
            }
        }
        // The search field belongs to the bottom bar; search mode here shows only the chip and results.
        composeRule.onNodeWithTag(MainInboxTestTags.TITLE).assertDoesNotExist()
        composeRule.onNodeWithTag(MainInboxTestTags.SEARCH_INPUT).assertDoesNotExist()
        composeRule.onNodeWithTag(MainInboxTestTags.TABS).assertDoesNotExist()
        composeRule.onNodeWithTag(MainInboxTestTags.UNREAD_CHIP).assertIsDisplayed()
        composeRule.onNodeWithTag(MainInboxTestTags.SEARCH_RESULTS).assertIsDisplayed()
        composeRule.onNodeWithTag(MainInboxTestTags.message(40)).assertIsDisplayed()
        composeRule.onNodeWithTag(MainInboxTestTags.UNREAD_CHIP).performClick()
        composeRule.runOnIdle { assertTrue(unreadOnly) }
    }

    @Test
    fun searchEmptyStateStillShowsAboveTheBottomSearchBox() {
        composeRule.setContent {
            CleanSmsTheme {
                InboxScreen(
                    pages = listOf(InboxPage.CategoryPage(MessageCategory.PERSONAL)),
                    selectedPageIndex = 0, scrollToTopRequest = 0,
                    allThreads = emptyList(), otpMessages = emptyList(), allItems = emptyList(), starredItems = emptyList(),
                    searchResults = emptyList(), searchMode = true, searchQuery = "zzz", unreadOnly = false,
                    selectionMode = false, selectedThreadIds = emptySet(), selectedMessageIds = emptySet(),
                    promoMuted = false, permissionRequired = false, showDeleteDialog = false,
                    onPageSelected = {}, onSearchModeChange = {}, onSearchQueryChange = {}, onUnreadOnlyChange = {},
                    onOpenStats = {}, onOpenSettings = {}, onNewMessage = {},
                    onThreadClick = {}, onThreadAvatarClick = {}, onThreadLongClick = {},
                    onOtpClick = {}, onOtpAvatarClick = {}, onOtpLongClick = {}, onCopyOtp = {}, onMessageClick = {},
                    onSelectAll = {}, onMarkAsRead = {}, onDeleteRequest = {}, onDeleteConfirm = {}, onDeleteDismiss = {},
                )
            }
        }
        composeRule.onNodeWithTag(MainInboxTestTags.SEARCH_RESULTS).assertIsDisplayed()
        composeRule.onNodeWithText("No messages found").assertIsDisplayed()
    }

    private val otpPage = InboxPage.Otp
    private val personalPage = InboxPage.CategoryPage(MessageCategory.PERSONAL)
    private val transactionsPage = InboxPage.CategoryPage(MessageCategory.TRANSACTIONAL)

    private fun showTabs(
        onReorder: (List<InboxPage>) -> Unit = {},
        onPageSelected: (Int) -> Unit = {},
    ) {
        composeRule.setContent {
            CleanSmsTheme {
                InboxScreen(
                    pages = listOf(otpPage, personalPage, transactionsPage),
                    selectedPageIndex = 0, scrollToTopRequest = 0,
                    allThreads = emptyList(), otpMessages = emptyList(), allItems = emptyList(), starredItems = emptyList(),
                    searchResults = emptyList(), searchMode = false, searchQuery = "", unreadOnly = false,
                    selectionMode = false, selectedThreadIds = emptySet(), selectedMessageIds = emptySet(),
                    promoMuted = false, permissionRequired = false, showDeleteDialog = false,
                    onPageSelected = onPageSelected, onSearchModeChange = {}, onSearchQueryChange = {}, onUnreadOnlyChange = {},
                    onOpenStats = {}, onOpenSettings = {}, onNewMessage = {}, onThreadClick = {}, onThreadAvatarClick = {},
                    onThreadLongClick = {}, onOtpClick = {}, onOtpAvatarClick = {}, onOtpLongClick = {}, onCopyOtp = {},
                    onMessageClick = {}, onSelectAll = {}, onMarkAsRead = {}, onDeleteRequest = {}, onDeleteConfirm = {},
                    onDeleteDismiss = {},
                    onReorderPages = onReorder,
                )
            }
        }
    }

    @Test
    fun holdingATabAndDraggingItPastItsNeighbourMovesIt() {
        var reordered: List<InboxPage>? = null
        showTabs(onReorder = { reordered = it })
        val neighbourWidth = composeRule.onNodeWithTag(MainInboxTestTags.tab(1)).getBoundsInRoot().let { it.right - it.left }

        composeRule.onNodeWithTag(MainInboxTestTags.tab(0)).performTouchInput {
            down(center)
            advanceEventTime(viewConfiguration.longPressTimeoutMillis + 100)
            // Past half of the neighbour, short of the one after it
            val step = neighbourWidth.toPx() * 0.75f / 10
            repeat(10) { moveBy(Offset(step, 0f)) }
            up()
        }

        composeRule.runOnIdle { assertEquals(listOf(personalPage, otpPage, transactionsPage), reordered) }
    }

    @Test
    fun theTabYouMoveBecomesTheActiveTab() {
        var reordered: List<InboxPage>? = null
        var selected = 0
        showTabs(onReorder = { reordered = it }, onPageSelected = { selected = it })
        val neighbourWidth = composeRule.onNodeWithTag(MainInboxTestTags.tab(2)).getBoundsInRoot().let { it.right - it.left }

        // OTPs (tab 0) is active; move Personal (tab 1) past Transactions
        composeRule.onNodeWithTag(MainInboxTestTags.tab(1)).performTouchInput {
            down(center)
            advanceEventTime(viewConfiguration.longPressTimeoutMillis + 100)
            val step = neighbourWidth.toPx() * 0.75f / 10
            repeat(10) { moveBy(Offset(step, 0f)) }
            up()
        }

        composeRule.runOnIdle {
            assertEquals(listOf(otpPage, transactionsPage, personalPage), reordered)
            assertEquals("Personal, now third, is selected", 2, selected)
        }
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun screenReaderUsersCanMoveATabWithAnAction() {
        var reordered: List<InboxPage>? = null
        showTabs(onReorder = { reordered = it })

        composeRule.onNodeWithTag(MainInboxTestTags.tab(1)).performCustomAccessibilityActionWithLabel("Move right")

        composeRule.runOnIdle { assertEquals(listOf(otpPage, transactionsPage, personalPage), reordered) }
    }
}
