package com.cleanersms.ui.thread

import com.cleanersms.ui.SenderRuleIcons
import com.cleanersms.ui.SenderMenu
import com.cleanersms.SenderRule
import android.text.style.URLSpan
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitLongPressOrCancellation
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cleanersms.AvatarColorResolver
import com.cleanersms.CategoryClassifier
import com.cleanersms.LinkifyUtil
import com.cleanersms.Message
import com.cleanersms.MessageCategory
import com.cleanersms.MessageListItem
import com.cleanersms.R
import com.cleanersms.SpamDetector
import com.cleanersms.TraiReport
import com.cleanersms.Trash
import com.cleanersms.classifier.SpamWarning
import com.cleanersms.ui.ContactAvatar
import com.cleanersms.ui.DateFormats
import com.cleanersms.ui.SelectableRowSurface
import com.cleanersms.ui.SelectionCheck
import com.cleanersms.ui.SelectionHeader
import com.cleanersms.ui.SelectionToolbar
import com.cleanersms.ui.SimIndicator
import com.cleanersms.ui.SimIndicatorEndInset
import com.cleanersms.ui.ComposerBar
import com.cleanersms.ui.SmsCounterLabel
import com.cleanersms.ui.adaptive.readableWidth
import com.cleanersms.ui.components.AppIconButton
import com.cleanersms.ui.newmessage.smsCounter
import com.cleanersms.ui.rememberIs24Hour
import com.cleanersms.ui.rememberLocale
import com.cleanersms.ui.rememberReducedMotion
import com.cleanersms.ui.rememberShowSimBadge
import com.cleanersms.ui.quickEffectsSpec
import com.cleanersms.ui.rowClickable
import com.cleanersms.ui.snappyEffectsSpec
import com.cleanersms.ui.snappySpatialSpec
import com.cleanersms.ui.spam.SuspectedSpamBanner
import com.cleanersms.ui.stampSpatialSpec
import com.cleanersms.ui.theme.Spacing
import com.cleanersms.ui.theme.tabular
import java.util.Locale

object ThreadDetailTestTags {
    const val BACK = "thread_back"
    const val CONTACT_NAME = "thread_contact_name"
    const val MESSAGE_LIST = "thread_message_list"
    const val COMPOSER = "thread_composer"
    const val COMPOSER_INPUT = "thread_composer_input"
    const val SEND = "thread_send"
    const val COMPOSER_COUNTER = "thread_composer_counter"
    const val COMPOSER_PARTS = "thread_composer_parts"
    const val STAR = "thread_star"
    const val REPORT_SPAM = "thread_report_spam"
    const val REPORT_DIALOG = "thread_report_dialog"
    const val REPORT_CONFIRM = "thread_report_confirm"
    const val DELETE = "thread_delete"
    const val FORWARD = "thread_forward"
    const val COPY = "thread_copy"
    const val DELETE_DIALOG = "thread_delete_dialog"
    const val DELETE_CONFIRM = "thread_delete_confirm"
    const val DELETE_THREAD = "thread_delete_thread"
    const val DELETE_THREAD_CONFIRM = "thread_delete_thread_confirm"
    const val SELECTION_STAR = "thread_selection_star"
    const val SELECTION_COPY = "thread_selection_copy"
    const val SELECTION_DELETE = "thread_selection_delete"
    const val HEADER = "thread_header"
    fun spamBanner(id: Long) = "thread_spam_banner_$id"
    fun spamDismiss(id: Long) = "thread_spam_dismiss_$id"
    fun messageMenu(id: Long) = "thread_message_menu_$id"
    fun starred(id: Long) = "thread_starred_$id"
    fun check(id: Long) = "thread_check_$id"
    fun message(id: Long) = "thread_message_$id"
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ThreadDetailScreen(
    contactName: String?,
    contactAddress: String?,
    contactPhotoUri: String?,
    category: MessageCategory,
    messages: List<Message>,
    messageText: String,
    showComposer: Boolean,
    selectedSimNumber: Int?,
    showSimSelector: Boolean,
    highlightedMessageId: Long?,
    scrollRequest: Int,
    starredIds: Set<Long>,
    onBack: () -> Unit,
    onAvatarClick: () -> Unit,
    onCall: () -> Unit,
    onMessageChange: (String) -> Unit,
    onSimToggle: () -> Unit,
    onSend: () -> Unit,
    onHighlightFinished: () -> Unit,
    onToggleStar: (List<Message>) -> Unit,
    onReportSpam: (Message) -> Unit,
    onDelete: (List<Message>) -> Unit,
    onForward: (Message) -> Unit,
    onCopy: (List<Message>) -> Unit,
    senderRules: Set<SenderRule> = emptySet(),
    onSenderRule: (SenderRule, Boolean) -> Unit = { _, _ -> },
    onDeleteThread: () -> Unit = {},
    spamWarnings: Map<Long, SpamWarning> = emptyMap(),
    onDismissSpam: (SpamWarning) -> Unit = {},
) {
    // TRAI takes complaints for 7 days, from the number that got the message (see TraiReport)
    val now = remember(messages) { System.currentTimeMillis() }
    val is24Hour = rememberIs24Hour()
    val locale = rememberLocale()
    val todayLabel = stringResource(R.string.date_today)
    val yesterdayLabel = stringResource(R.string.date_yesterday)
    val listItems = remember(messages, now, locale, todayLabel, yesterdayLabel) {
        createMessageListItems(
            messages = messages,
            nowMillis = now,
            locale = locale,
            todayLabel = todayLabel,
            yesterdayLabel = yesterdayLabel,
        )
    }
    val firstLineMiddle = rememberFirstLineMiddle()
    val showSimBadge = rememberShowSimBadge()
    var pendingReport by remember { mutableStateOf<Message?>(null) }
    pendingReport?.let { message ->
        TraiReportDialog(
            message = message,
            showSimSlot = showSimSelector,
            onConfirm = {
                pendingReport = null
                onReportSpam(message)
            },
            onDismiss = { pendingReport = null },
        )
    }
    var selectedIds by rememberSaveable { mutableStateOf(emptySet<Long>()) }
    // From the messages that still exist, so one deleted elsewhere leaves the selection by itself
    val selected = remember(messages, selectedIds) { messages.filter { it.id in selectedIds } }
    val selecting = selected.isNotEmpty()
    BackHandler(enabled = selecting) { selectedIds = emptySet() }

    var pendingDelete by remember { mutableStateOf<List<Message>?>(null) }
    var confirmDeleteThread by remember { mutableStateOf(false) }
    if (confirmDeleteThread) {
        AlertDialog(
            onDismissRequest = { confirmDeleteThread = false },
            title = { Text(stringResource(R.string.delete_thread_title)) },
            text = { Text(stringResource(R.string.delete_thread_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmDeleteThread = false
                        onDeleteThread()
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    shapes = ButtonDefaults.shapes(),
                    modifier = Modifier.testTag(ThreadDetailTestTags.DELETE_THREAD_CONFIRM),
                ) { Text(stringResource(R.string.dialog_delete_positive)) }
            },
            dismissButton = {
                TextButton(
                    onClick = { confirmDeleteThread = false },
                    shapes = ButtonDefaults.shapes(),
                ) { Text(stringResource(R.string.dialog_delete_negative)) }
            },
        )
    }
    pendingDelete?.let { toDelete ->
        AlertDialog(
            modifier = Modifier.testTag(ThreadDetailTestTags.DELETE_DIALOG),
            onDismissRequest = { pendingDelete = null },
            title = {
                Text(
                    if (toDelete.size == 1) stringResource(R.string.thread_delete_title)
                    else pluralStringResource(R.plurals.thread_delete_title_multiple, toDelete.size, toDelete.size),
                )
            },
            text = { Text(stringResource(R.string.trash_delete_note, Trash.KEEP_DAYS)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingDelete = null
                        selectedIds = emptySet()
                        onDelete(toDelete)
                    },
                    shapes = ButtonDefaults.shapes(),
                    modifier = Modifier.testTag(ThreadDetailTestTags.DELETE_CONFIRM),
                ) { Text(stringResource(R.string.dialog_delete_positive)) }
            },
            dismissButton = {
                TextButton(
                    onClick = { pendingDelete = null },
                    shapes = ButtonDefaults.shapes(),
                ) { Text(stringResource(R.string.dialog_delete_negative)) }
            },
        )
    }
    val listState = rememberLazyListState()

    var positioned by remember { mutableStateOf(false) }
    LaunchedEffect(scrollRequest) {
        // A message arriving mid-selection must not move the list under the finger
        if (listItems.isEmpty() || (positioned && selecting)) return@LaunchedEffect
        positioned = true
        val targetIndex = highlightedMessageId?.let { id ->
            listItems.indexOfFirst { it is MessageListItem.MessageItem && it.message.id == id }
                .takeIf { it >= 0 }
        }
        listState.scrollToItem(targetIndex ?: listItems.lastIndex)
    }

    // The list shrinks while the keyboard opens and would keep its top item anchored, pushing the
    // newest messages out of view. If the reader was at the end, keep it pinned there; if they had
    // scrolled up to older messages, leave their position alone.
    val imeInsets = WindowInsets.ime
    val density = LocalDensity.current
    LaunchedEffect(listState) {
        var stickToEnd = true
        snapshotFlow { imeInsets.getBottom(density) to listState.isAtEnd() }.collect { (imeBottom, atEnd) ->
            val count = listState.layoutInfo.totalItemsCount
            if (imeBottom == 0) stickToEnd = atEnd else if (stickToEnd && count > 0) listState.scrollToItem(count - 1)
        }
    }

    // The toolbar takes the composer's place. Without one it floats over the messages, which stay put; a list
    // that scrolls gets room at its end to bring the last ones out from behind it. (One too short to scroll
    // sits at the bottom, where that room would push it up.)
    val focusManager = LocalFocusManager.current
    LaunchedEffect(selecting) { if (selecting) focusManager.clearFocus() }
    val scrolls by remember { derivedStateOf { listState.canScrollForward || listState.canScrollBackward } }
    var composerHeight by remember { mutableStateOf(0.dp) }

    Surface(color = MaterialTheme.colorScheme.background) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            Column(
                Modifier
                    .fillMaxHeight()
                    .readableWidth()
                    .safeDrawingPadding(),
            ) {
                ThreadHeader(
                    contactName = contactName,
                    contactAddress = contactAddress,
                    contactPhotoUri = contactPhotoUri,
                    showCall = category == MessageCategory.PERSONAL && !contactAddress.isNullOrEmpty(),
                    onBack = onBack,
                    onAvatarClick = onAvatarClick,
                    onCall = onCall,
                    senderRules = senderRules,
                    onSenderRule = onSenderRule,
                    onDeleteThread = { confirmDeleteThread = true },
                    selectionCount = selected.size,
                    onExitSelection = { selectedIds = emptySet() },
                )
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .testTag(ThreadDetailTestTags.MESSAGE_LIST),
                    contentPadding = PaddingValues(
                        start = Spacing.Sm,
                        top = Spacing.Xs,
                        end = Spacing.Sm,
                        bottom = if (selecting && !showComposer && scrolls) Spacing.Sm + SELECTION_TOOLBAR_SPACE else Spacing.Sm,
                    ),
                    verticalArrangement = Arrangement.Bottom,
                ) {
                    listItems.forEachIndexed { index, item ->
                        when (item) {
                            is MessageListItem.DayIndicator -> stickyHeader(key = "day:${item.timestamp}:$index") {
                                DayIndicator(item.label)
                            }
                            is MessageListItem.MessageItem -> item(key = "message:${item.message.id}") {
                                Column(
                                    Modifier.animateItem(
                                        fadeInSpec = snappyEffectsSpec(),
                                        placementSpec = snappySpatialSpec(),
                                        fadeOutSpec = quickEffectsSpec(),
                                    ),
                                ) {
                                    // The warning belongs to this exact message, not the sender/thread.
                                    spamWarnings[item.message.id]?.let { warning ->
                                        SuspectedSpamBanner(
                                            warning = warning,
                                            onDismiss = { onDismissSpam(warning) },
                                            dismissModifier = Modifier.testTag(ThreadDetailTestTags.spamDismiss(item.message.id)),
                                            modifier = Modifier
                                                .padding(start = Spacing.Sm, end = Spacing.Sm, top = Spacing.Xs)
                                                .testTag(ThreadDetailTestTags.spamBanner(item.message.id)),
                                        )
                                    }
                                    MessageBubble(
                                        message = item.message,
                                        highlighted = item.message.id == highlightedMessageId,
                                        onHighlightFinished = onHighlightFinished,
                                        starred = item.message.id in starredIds,
                                        now = now,
                                        is24Hour = is24Hour,
                                        locale = locale,
                                        showSimBadge = showSimBadge,
                                        firstLineMiddle = firstLineMiddle,
                                        selecting = selecting,
                                        selected = item.message.id in selectedIds,
                                        onSelect = { selectedIds = selectedIds + item.message.id },
                                        onToggleSelected = {
                                            selectedIds = if (item.message.id in selectedIds) selectedIds - item.message.id else selectedIds + item.message.id
                                        },
                                        onToggleStar = { onToggleStar(listOf(item.message)) },
                                        onReport = { pendingReport = item.message },
                                        onDelete = { pendingDelete = listOf(item.message) },
                                        onForward = { onForward(item.message) },
                                        onCopy = { onCopy(listOf(item.message)) },
                                    )
                                }
                            }
                        }
                    }
                }
                if (showComposer) {
                    // Holds the composer's height while selecting, so the messages above stay put
                    Box(Modifier.fillMaxWidth().heightIn(min = if (selecting) composerHeight else 0.dp)) {
                        this@Column.AnimatedVisibility(
                            visible = !selecting,
                            enter = fadeIn(snappyEffectsSpec()),
                            exit = fadeOut(quickEffectsSpec()),
                        ) {
                            Box(Modifier.onSizeChanged { composerHeight = with(density) { it.height.toDp() } }) {
                                MessageComposer(
                                    message = messageText,
                                    selectedSimNumber = selectedSimNumber,
                                    showSimSelector = showSimSelector,
                                    onMessageChange = onMessageChange,
                                    onSimToggle = onSimToggle,
                                    onSend = onSend,
                                )
                            }
                        }
                    }
                }
            }
        }

        Box(Modifier.fillMaxSize().safeDrawingPadding().padding(bottom = if (showComposer) Spacing.Xs else Spacing.Lg)) {
            val allStarred = selecting && selected.all { it.id in starredIds }
            SelectionToolbar(
                visible = selecting,
                allSelected = selected.size == messages.size,
                onSelectAll = { selectedIds = if (selected.size == messages.size) emptySet() else messages.mapTo(HashSet()) { it.id } },
                modifier = Modifier.align(Alignment.BottomCenter),
            ) {
                AppIconButton(
                    onClick = {
                        onToggleStar(selected)
                        selectedIds = emptySet()
                    },
                    icon = painterResource(if (allStarred) R.drawable.ic_star else R.drawable.ic_star_outline),
                    contentDescription = stringResource(if (allStarred) R.string.thread_unstar else R.string.thread_star),
                    enabled = selecting,
                    modifier = Modifier.testTag(ThreadDetailTestTags.SELECTION_STAR),
                )
                AppIconButton(
                    onClick = {
                        onCopy(selected)
                        selectedIds = emptySet()
                    },
                    icon = painterResource(R.drawable.ic_copy),
                    contentDescription = stringResource(R.string.thread_copy),
                    enabled = selecting,
                    modifier = Modifier.testTag(ThreadDetailTestTags.SELECTION_COPY),
                )
                AppIconButton(
                    onClick = { pendingDelete = selected },
                    icon = painterResource(R.drawable.ic_delete),
                    contentDescription = stringResource(R.string.thread_delete),
                    enabled = selecting,
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.testTag(ThreadDetailTestTags.SELECTION_DELETE),
                )
            }
        }
    }
}

@Composable
private fun ThreadHeader(
    contactName: String?,
    contactAddress: String?,
    contactPhotoUri: String?,
    showCall: Boolean,
    onBack: () -> Unit,
    onAvatarClick: () -> Unit,
    onCall: () -> Unit,
    senderRules: Set<SenderRule>,
    onSenderRule: (SenderRule, Boolean) -> Unit,
    onDeleteThread: () -> Unit,
    selectionCount: Int,
    onExitSelection: () -> Unit,
) {
    val label = contactName ?: contactAddress ?: stringResource(R.string.thread_unknown_contact)
    val context = LocalContext.current
    val (avatarBackground, avatarForeground) = remember(label) { AvatarColorResolver.resolve(context, label) }
    val avatarDescription = stringResource(R.string.thread_contact_avatar)
    val openContactLabel = stringResource(R.string.thread_open_contact)
    // Never shrinks: with large text the name and number stand taller than "1 selected", and swapping
    // them must not move the messages below
    var tallest by remember { mutableIntStateOf(0) }
    Surface(Modifier.testTag(ThreadDetailTestTags.HEADER)) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 64.dp)
                    .padding(start = Spacing.Xs, end = Spacing.Md, top = Spacing.Sm, bottom = Spacing.Sm)
                    .heightIn(min = with(LocalDensity.current) { tallest.toDp() })
                    .onSizeChanged { tallest = maxOf(tallest, it.height) },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SelectionHeader(
                    selectionCount = selectionCount,
                    onExitSelection = onExitSelection,
                    title = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            AppIconButton(
                                onClick = onBack,
                                icon = painterResource(R.drawable.ic_arrow_back),
                                contentDescription = stringResource(R.string.settings_back),
                                modifier = Modifier.testTag(ThreadDetailTestTags.BACK),
                            )
                            ContactAvatar(
                                label = label,
                                photoUri = contactPhotoUri,
                                size = 48.dp,
                                background = Color(avatarBackground),
                                foreground = Color(avatarForeground),
                                modifier = Modifier
                                    .rowClickable(onClick = onAvatarClick, onClickLabel = openContactLabel)
                                    .semantics { contentDescription = avatarDescription },
                            )
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(horizontal = Spacing.Md),
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        label,
                                        style = MaterialTheme.typography.titleLargeEmphasized,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false).testTag(ThreadDetailTestTags.CONTACT_NAME),
                                    )
                                    SenderRuleIcons(senderRules)
                                }
                                if (contactAddress != null && contactAddress != label) {
                                    Text(
                                        contactAddress,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        style = MaterialTheme.typography.bodySmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    },
                ) {
                    if (showCall) {
                        AppIconButton(
                            onClick = onCall,
                            icon = painterResource(R.drawable.ic_call),
                            contentDescription = stringResource(R.string.thread_call),
                        )
                    }
                    if (!contactAddress.isNullOrBlank()) {
                        AppIconButton(
                            onClick = onDeleteThread,
                            icon = painterResource(R.drawable.ic_delete),
                            contentDescription = stringResource(R.string.sender_delete_thread),
                            modifier = Modifier.testTag(ThreadDetailTestTags.DELETE_THREAD),
                        )
                        SenderMenu(senderRules, onSenderRule)
                    }
                }
            }
        }
    }
}

/** The conversation's bubbles only to look at: no menus, no selection, and links that don't open. Starts at the newest. */
@Composable
internal fun MessagePreview(messages: List<Message>, starredIds: Set<Long>, modifier: Modifier = Modifier) {
    val now = remember { System.currentTimeMillis() }
    val is24Hour = rememberIs24Hour()
    val locale = rememberLocale()
    val todayLabel = stringResource(R.string.date_today)
    val yesterdayLabel = stringResource(R.string.date_yesterday)
    val listItems = remember(messages, now, locale, todayLabel, yesterdayLabel) {
        createMessageListItems(
            messages = messages,
            nowMillis = now,
            locale = locale,
            todayLabel = todayLabel,
            yesterdayLabel = yesterdayLabel,
        )
    }
    val firstLineMiddle = rememberFirstLineMiddle()
    val showSimBadge = rememberShowSimBadge()
    LazyColumn(modifier, state = rememberLazyListState(initialFirstVisibleItemIndex = listItems.lastIndex.coerceAtLeast(0))) {
        listItems.forEach { item ->
            when (item) {
                is MessageListItem.DayIndicator -> item(key = "day:${item.timestamp}") { DayIndicator(item.label) }
                is MessageListItem.MessageItem -> item(key = item.message.id) {
                    MessageBubble(
                        message = item.message,
                        highlighted = false,
                        onHighlightFinished = {},
                        starred = item.message.id in starredIds,
                        now = now,
                        is24Hour = is24Hour,
                        locale = locale,
                        showSimBadge = showSimBadge,
                        firstLineMiddle = firstLineMiddle,
                        selecting = false,
                        selected = false,
                        onSelect = {},
                        onToggleSelected = {},
                        onToggleStar = {},
                        onReport = {},
                        onDelete = {},
                        onForward = {},
                        onCopy = {},
                        readOnly = true,
                    )
                }
            }
        }
    }
}

@Composable
private fun MessageBubble(
    message: Message,
    highlighted: Boolean,
    onHighlightFinished: () -> Unit,
    starred: Boolean,
    now: Long,
    is24Hour: Boolean,
    locale: Locale,
    showSimBadge: Boolean,
    firstLineMiddle: Dp,
    selecting: Boolean,
    selected: Boolean,
    onSelect: () -> Unit,
    onToggleSelected: () -> Unit,
    onToggleStar: () -> Unit,
    onReport: () -> Unit,
    onDelete: () -> Unit,
    onForward: () -> Unit,
    onCopy: () -> Unit,
    modifier: Modifier = Modifier,
    readOnly: Boolean = false,
) {
    val incoming = message.type == TelephonyMessageType.INCOMING
    val spam = remember(message.body, incoming) { incoming && SpamDetector.isSpam(message.body) }
    val colors = MaterialTheme.colorScheme
    val layoutDirection = LocalLayoutDirection.current
    val rtl = layoutDirection == LayoutDirection.Rtl
    val checkShift = if (incoming == rtl) SELECTION_CHECK_OFFSET else -SELECTION_CHECK_OFFSET
    val colorSpec = quickEffectsSpec<Color>()
    // Both bubble colours sit at the same tone as the selected row behind them, so a selected bubble turns to surface
    val baseColor by animateColorAsState(
        when { selected -> colors.surface; incoming -> colors.surfaceContainerHigh; else -> colors.primaryContainer }, colorSpec, label = "bubble",
    )
    val contentColor by animateColorAsState(
        when { selected -> colors.onSurface; incoming -> colors.onSurface; else -> colors.onPrimaryContainer }, colorSpec, label = "bubbleContent",
    )
    val selection = animateFloatAsState(if (selected) 1f else 0f, stampSpatialSpec(), label = "messageSelection")
    val reducedMotion = rememberReducedMotion()
    val highlight = remember(message.id) { Animatable(0f) }
    // One quick 140ms-in/140ms-out pulse: long enough to find the message, short enough not to hold
    // the interaction; with reduced motion it finishes at once without drawing anything.
    LaunchedEffect(highlighted) {
        if (highlighted) {
            if (reducedMotion) {
                highlight.snapTo(0f)
                onHighlightFinished()
            } else {
                highlight.animateTo(1f, snappyEffectsSpec())
                highlight.animateTo(0f, snappyEffectsSpec())
                onHighlightFinished()
            }
        }
    }

    val menu = @Composable { modifier: Modifier, iconTop: Dp, iconEnd: Dp ->
        MessageMenu(
            messageId = message.id,
            starred = starred,
            // TRAI takes complaints about any received message, labelled or not, for 7 days
            report = when {
                !incoming || message.address == TraiReport.SHORT_CODE -> ReportOption.Hidden
                TraiReport.canReport(message.date, now) -> ReportOption.Available
                else -> ReportOption.Expired
            },
            tint = contentColor.copy(alpha = 0.7f),
            iconTop = iconTop,
            iconEnd = iconEnd,
            onToggleStar = onToggleStar,
            onReport = onReport,
            onDelete = onDelete,
            onForward = onForward,
            onCopy = onCopy,
            modifier = modifier,
        )
    }
    // The highlight runs 4dp outside the bubble all round, so each corner is the bubble's own plus 4dp:
    // 22 -> 26, and 6 -> 10 at the tucked one. The space outside keeps neighbours apart.
    val highlightShape = bubbleShape(incoming, BUBBLE_CORNER + Spacing.Xs, BUBBLE_TUCK + Spacing.Xs)
    Box(modifier.padding(vertical = Spacing.Xs)) {
        SelectableRowSurface(selected, shape = highlightShape) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(if (readOnly) Modifier else Modifier.onLongPress(onSelect))
                    .then(if (selecting) Modifier.toggleable(selected, role = Role.Checkbox) { onToggleSelected() } else Modifier)
                    .padding(Spacing.Xs)
                    .testTag(ThreadDetailTestTags.message(message.id)),
                horizontalArrangement = if (incoming) Arrangement.Start else Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .padding(
                            start = if (incoming) 0.dp else 60.dp,
                            end = if (incoming) 60.dp else 0.dp,
                        )
                        .padding(top = if (spam) Spacing.Md else 0.dp),
                ) {
                    Surface(
                        color = baseColor,
                        // Large rounded bubbles with one tight corner pointing at who sent it
                        shape = bubbleShape(incoming, BUBBLE_CORNER, BUBBLE_TUCK),
                    ) {
                        Box(
                            Modifier.drawBehind {
                                // Highlight pulse drawn at 32% primary behind the content: identical to a
                                // 32% lerp of the bubble colour, but read in the draw phase so no
                                // recomposition or extra layer per frame.
                                val alpha = highlight.value * 0.32f
                                if (alpha > 0f) drawRect(colors.primary, alpha = alpha)
                            },
                        ) {
                            val topPadding = if (spam) Spacing.Lg else Spacing.Md
                            Column(Modifier.padding(start = Spacing.Lg, top = topPadding, end = Spacing.Lg, bottom = Spacing.Sm)) {
                                // Only the text makes room for the menu's dots; the time row keeps the bubble's edge
                                MessageBody(
                                    message.body,
                                    contentColor,
                                    onSelect.takeUnless { selecting || readOnly },
                                    Modifier.padding(end = if (readOnly) 0.dp else 20.dp),
                                    emphasizeOtp = incoming,
                                )
                                Row(
                                    modifier = Modifier
                                        .align(Alignment.End)
                                        .padding(top = Spacing.Xs),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    if (starred) {
                                        Icon(
                                            painterResource(R.drawable.ic_star),
                                            contentDescription = stringResource(R.string.thread_starred),
                                            tint = contentColor,
                                            modifier = Modifier
                                                .padding(end = Spacing.Xs)
                                                .size(METADATA_ICON_SIZE)
                                                .testTag(ThreadDetailTestTags.starred(message.id)),
                                        )
                                    }
                                    // Status before the time, so the SIM (or the time) always ends the row under the menu.
                                    // Outbox/queued messages show no mark until the radio reports back.
                                    val sent = message.type == TelephonyMessageType.SENT
                                    val failedText = when {
                                        message.type == TelephonyMessageType.FAILED -> R.string.thread_failed_status
                                        sent && message.status == STATUS_FAILED -> R.string.thread_not_delivered_status
                                        else -> null
                                    }
                                    if (failedText != null) {
                                        Icon(
                                            painterResource(R.drawable.ic_warning),
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.error,
                                            modifier = Modifier.size(WARNING_ICON_SIZE),
                                        )
                                        Text(
                                            stringResource(failedText),
                                            color = MaterialTheme.colorScheme.error,
                                            style = MaterialTheme.typography.labelSmall,
                                            modifier = Modifier.padding(start = Spacing.Xxs, end = Spacing.Xs),
                                        )
                                    } else if (sent) {
                                        val delivered = message.status == STATUS_COMPLETE
                                        Icon(
                                            painterResource(if (delivered) R.drawable.ic_done_all else R.drawable.ic_check),
                                            contentDescription = stringResource(if (delivered) R.string.thread_delivered_status else R.string.thread_sent_status),
                                            tint = contentColor,
                                            modifier = Modifier
                                                .padding(end = Spacing.Xs)
                                                .size(METADATA_ICON_SIZE),
                                        )
                                    }
                                    Text(
                                        DateFormats.messageTime(message.date, now, is24Hour, locale),
                                        color = colors.onSurfaceVariant,
                                        style = MaterialTheme.typography.labelSmall.tabular(),
                                    )
                                    if (showSimBadge) {
                                        message.simSlot?.let {
                                            Spacer(Modifier.width(Spacing.Xs))
                                            SimIndicator(
                                                it,
                                                color = colors.onSurfaceVariant,
                                                description = stringResource(R.string.sim_badge, it),
                                            )
                                        }
                                    }
                                }
                            }
                            // The 48dp touch target sits inside the bubble's top-right corner (clipped to it). Within
                            // it, the visible dots line up with the visible end of the time row below and sit level
                            // with the first line of text. Insets measured from the artwork: the dots end 7.5dp inside
                            // their 18dp icon, the SIM card outline 4.5dp inside its 18dp glyph; text ends flush.
                            val rowEndInset = if (showSimBadge && message.simSlot != null) SimIndicatorEndInset else 0.dp
                            if (!selecting && !readOnly) menu(
                                Modifier.align(Alignment.TopEnd),
                                topPadding + firstLineMiddle - MENU_ICON_SIZE / 2,
                                Spacing.Lg + rowEndInset - MENU_DOTS_END_INSET,
                            )
                        }
                    }
                    if (spam) {
                        val badgeShift = if (rtl) -SPAM_BADGE_SHIFT else SPAM_BADGE_SHIFT
                        SpamBadge(
                            Modifier
                                .align(Alignment.TopStart)
                                .offset { IntOffset(x = (badgeShift * selection.value).roundToPx(), y = 0) } // out of the check's way
                                .graphicsLayer { translationY = -size.height / 2f },
                        )
                    }
                }
            }
        }
        // On the corner at the screen's edge, where every bubble starts, so the checks line up whatever the
        // bubbles' widths. Outside the highlight, which would clip it.
        SelectionCheck(
            selection,
            Modifier
                .align(if (incoming) Alignment.TopStart else Alignment.TopEnd)
                .offset(x = checkShift, y = -SELECTION_CHECK_OFFSET)
                .size(22.dp)
                .testTag(ThreadDetailTestTags.check(message.id)),
            iconSize = 14.dp,
        )
    }
}

private enum class ReportOption { Hidden, Available, Expired }

@Composable
private fun MessageMenu(
    messageId: Long,
    starred: Boolean,
    report: ReportOption,
    tint: Color,
    iconTop: Dp,
    iconEnd: Dp,
    onToggleStar: () -> Unit,
    onReport: () -> Unit,
    onDelete: () -> Unit,
    onForward: () -> Unit,
    onCopy: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var expanded by remember { mutableStateOf(false) }
    val interaction = remember { MutableInteractionSource() }
    val description = stringResource(R.string.thread_message_options)
    Box(
        modifier
            .size(48.dp)
            .clickable(interactionSource = interaction, indication = null, role = Role.Button) { expanded = true }
            .semantics { contentDescription = description }
            .testTag(ThreadDetailTestTags.messageMenu(messageId)),
    ) {
        Icon(
            painterResource(R.drawable.ic_more_vert),
            contentDescription = null,
            tint = tint,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = iconTop, end = iconEnd)
                .size(MENU_ICON_SIZE)
                .indication(interaction, ripple(bounded = false, radius = 16.dp)),
        )
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            if (report != ReportOption.Hidden) {
                DropdownMenuItem(
                    text = {
                        Column {
                            Text(stringResource(R.string.thread_report_spam))
                            if (report == ReportOption.Expired) {
                                Text(
                                    stringResource(R.string.thread_report_spam_expired),
                                    style = MaterialTheme.typography.bodySmall,
                                )
                            }
                        }
                    },
                    leadingIcon = { Icon(painterResource(R.drawable.ic_flag), contentDescription = null) },
                    enabled = report == ReportOption.Available,
                    onClick = {
                        expanded = false
                        onReport()
                    },
                    modifier = Modifier.testTag(ThreadDetailTestTags.REPORT_SPAM),
                )
            }
            DropdownMenuItem(
                text = { Text(stringResource(if (starred) R.string.thread_unstar else R.string.thread_star)) },
                leadingIcon = {
                    Icon(
                        painterResource(if (starred) R.drawable.ic_star else R.drawable.ic_star_outline),
                        contentDescription = null,
                    )
                },
                onClick = {
                    expanded = false
                    onToggleStar()
                },
                modifier = Modifier.testTag(ThreadDetailTestTags.STAR),
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.thread_forward)) },
                leadingIcon = { Icon(painterResource(R.drawable.ic_forward), contentDescription = null) },
                onClick = {
                    expanded = false
                    onForward()
                },
                modifier = Modifier.testTag(ThreadDetailTestTags.FORWARD),
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.thread_copy)) },
                leadingIcon = { Icon(painterResource(R.drawable.ic_copy), contentDescription = null) },
                onClick = {
                    expanded = false
                    onCopy()
                },
                modifier = Modifier.testTag(ThreadDetailTestTags.COPY),
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.thread_delete), color = MaterialTheme.colorScheme.error) },
                leadingIcon = {
                    Icon(
                        painterResource(R.drawable.ic_delete),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                    )
                },
                onClick = {
                    expanded = false
                    onDelete()
                },
                modifier = Modifier.testTag(ThreadDetailTestTags.DELETE),
            )
        }
    }
}

@Composable
private fun TraiReportDialog(message: Message, showSimSlot: Boolean, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        modifier = Modifier.testTag(ThreadDetailTestTags.REPORT_DIALOG),
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.trai_report_title)) },
        text = {
            Column {
                val slot = message.simSlot?.takeIf { showSimSlot }
                Text(
                    if (slot != null) stringResource(R.string.trai_report_body_sim, slot)
                    else stringResource(R.string.trai_report_body),
                )
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerHighest,
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.padding(top = Spacing.Lg).fillMaxWidth(),
                ) {
                    // The whole message goes in the complaint; long ones scroll here
                    Text(
                        TraiReport.complaint(message.body, message.address, message.date),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier
                            .heightIn(max = 240.dp)
                            .verticalScroll(rememberScrollState())
                            .padding(Spacing.Md),
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onConfirm,
                shapes = ButtonDefaults.shapes(),
                modifier = Modifier.testTag(ThreadDetailTestTags.REPORT_CONFIRM),
            ) {
                Text(stringResource(R.string.trai_report_send))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, shapes = ButtonDefaults.shapes()) {
                Text(stringResource(R.string.trai_report_cancel))
            }
        },
    )
}

/**
 * Optical middle of a message's first line, from the top of the text: its baseline minus half the cap
 * height (~0.7em in the app's fonts). Measured once with the body's own style, so it follows the
 * user's font and text size. (Writing each bubble's text layout into state instead kept long threads
 * re-laying out, which stopped the keyboard from opening.)
 */
@Composable
private fun rememberFirstLineMiddle(): Dp {
    val measurer = rememberTextMeasurer(cacheSize = 1)
    val style = MaterialTheme.typography.bodyLarge
    val density = LocalDensity.current
    return remember(style, density) {
        val baseline = measurer.measure("H", style).firstBaseline
        with(density) { baseline.toDp() - style.fontSize.toDp() * 0.35f }
    }
}

/** [onSelect] is null while selecting: links then only look like links, so a tap on one selects its message. */
@Composable
private fun MessageBody(
    body: String,
    color: Color,
    onSelect: (() -> Unit)?,
    modifier: Modifier = Modifier,
    emphasizeOtp: Boolean = false,
) {
    val linkColor = MaterialTheme.colorScheme.primary
    val linksOpen = onSelect != null
    val otp = remember(body, emphasizeOtp) {
        if (emphasizeOtp) CategoryClassifier.extractHighPrecisionOtp(body) else null
    }
    val text = remember(body, linkColor, linksOpen, otp) {
        val linked = LinkifyUtil.linkify(body)
        val style = androidx.compose.ui.text.SpanStyle(color = linkColor, textDecoration = TextDecoration.Underline)
        buildAnnotatedString {
            append(body)
            // The code itself carries a touch of weight, without disturbing the text or its actions
            otp?.let { code ->
                val start = body.indexOf(code)
                if (start >= 0) addStyle(SpanStyle(fontWeight = FontWeight.SemiBold), start, start + code.length)
            }
            linked.getSpans(0, linked.length, URLSpan::class.java).forEach { span ->
                val start = linked.getSpanStart(span)
                val end = linked.getSpanEnd(span)
                if (linksOpen) addLink(LinkAnnotation.Url(span.url, TextLinkStyles(style = style)), start, end) else addStyle(style, start, end)
            }
        }
    }
    val selectLabel = stringResource(R.string.thread_select)
    Text(
        text,
        color = color,
        style = MaterialTheme.typography.bodyLarge.copy(lineHeight = 24.sp),
        // The touch gesture is on the whole row (onLongPress); this is its screen reader action
        modifier = modifier.semantics { onSelect?.let { onLongClick(selectLabel) { it(); true } } },
    )
}

/**
 * Tap and hold anywhere on the row, links and the menu button included. They'd swallow the press from a plain
 * combinedClickable, and a held link would open on release; here the rest of the gesture is taken from them.
 */
@Composable
private fun Modifier.onLongPress(action: () -> Unit): Modifier {
    val currentAction by rememberUpdatedState(action)
    val haptics = LocalHapticFeedback.current
    return pointerInput(Unit) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            if (awaitLongPressOrCancellation(down.id) == null) return@awaitEachGesture
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            currentAction()
            do {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                event.changes.forEach { it.consume() }
            } while (event.changes.any { it.pressed })
        }
    }
}

@Composable
private fun SpamBadge(modifier: Modifier = Modifier) {
    Surface(
        color = MaterialTheme.colorScheme.error,
        shape = CircleShape,
        modifier = modifier,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = Spacing.Sm, vertical = Spacing.Xxs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                painterResource(R.drawable.ic_warning),
                contentDescription = stringResource(R.string.thread_spam_warning),
                tint = MaterialTheme.colorScheme.onError,
                modifier = Modifier.size(12.dp),
            )
            Text(
                stringResource(R.string.thread_spam),
                color = MaterialTheme.colorScheme.onError,
                style = MaterialTheme.typography.labelMedium,
                modifier = Modifier.padding(start = Spacing.Xxs),
            )
        }
    }
}

@Composable
private fun DayIndicator(label: String) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.background)
            .padding(top = Spacing.Md, bottom = Spacing.Sm),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            color = MaterialTheme.colorScheme.secondaryContainer,
            shape = CircleShape,
        ) {
            Text(
                label,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
                style = MaterialTheme.typography.labelMedium,
                modifier = Modifier.padding(horizontal = Spacing.Lg, vertical = Spacing.Xs),
            )
        }
    }
}

@Composable
private fun MessageComposer(
    message: String,
    selectedSimNumber: Int?,
    showSimSelector: Boolean,
    onMessageChange: (String) -> Unit,
    onSimToggle: () -> Unit,
    onSend: () -> Unit,
) {
    val counter = smsCounter(message)
    val hint = stringResource(R.string.thread_message_hint)
    ComposerBar(
        // The counter rides in the field's lip once there's something typed
        lip = if (message.isEmpty()) null else {
            { SmsCounterLabel(counter, ThreadDetailTestTags.COMPOSER_COUNTER, ThreadDetailTestTags.COMPOSER_PARTS) }
        },
        simSlot = selectedSimNumber?.takeIf { showSimSelector },
        onSimToggle = onSimToggle,
        sendEnabled = message.isNotBlank(),
        onSend = onSend,
        sendTestTag = ThreadDetailTestTags.SEND,
        modifier = Modifier.testTag(ThreadDetailTestTags.COMPOSER),
    ) {
        BasicTextField(
            value = message,
            onValueChange = onMessageChange,
            maxLines = 4,
            textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            modifier = Modifier
                .weight(1f)
                .heightIn(min = 48.dp)
                .padding(vertical = Spacing.Md)
                .semantics { contentDescription = hint }
                .testTag(ThreadDetailTestTags.COMPOSER_INPUT),
            decorationBox = { input ->
                Box(contentAlignment = Alignment.CenterStart) {
                    if (message.isEmpty()) {
                        Text(hint, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    input()
                }
            },
        )
    }
}

private fun LazyListState.isAtEnd(): Boolean {
    val last = layoutInfo.visibleItemsInfo.lastOrNull() ?: return true
    return last.index == layoutInfo.totalItemsCount - 1
}

private object TelephonyMessageType {
    const val INCOMING = 1
    const val SENT = 2
    const val FAILED = 5
}

/** An asymmetric bubble: generously round, with the corner on the sender's side tucked in tight. */
private fun bubbleShape(incoming: Boolean, radius: Dp, tucked: Dp) = RoundedCornerShape(
    topStart = radius,
    topEnd = radius,
    bottomEnd = if (incoming) radius else tucked,
    bottomStart = if (incoming) tucked else radius,
)

private val BUBBLE_CORNER = 22.dp
private val BUBBLE_TUCK = 6.dp

private const val STATUS_COMPLETE = 0
private const val STATUS_FAILED = 64
private val MENU_ICON_SIZE = 18.dp
private val SPAM_BADGE_SHIFT = 16.dp
private val SELECTION_CHECK_OFFSET = 6.dp
private val SELECTION_TOOLBAR_SPACE = 80.dp // the 64dp toolbar and its 16dp margin
private val METADATA_ICON_SIZE = 16.dp // M3 inline metadata icons (star, delivery state)
// The warning triangle fills its whole artboard, so it reads bigger than the star or ticks at the same size
private val WARNING_ICON_SIZE = 13.dp
private val MENU_DOTS_END_INSET = 7.5.dp // ic_more_vert dots end at x=14 of 24

fun createMessageListItems(
    messages: List<Message>,
    nowMillis: Long = System.currentTimeMillis(),
    locale: Locale = Locale.getDefault(),
    todayLabel: String = "Today",
    yesterdayLabel: String = "Yesterday",
): List<MessageListItem> {
    if (messages.isEmpty()) return emptyList()
    val result = mutableListOf<MessageListItem>()
    var lastDay: String? = null
    val skipFirstIndicator = messages.all { DateFormats.sameDay(it.date, nowMillis) }
    var firstIndicator = true
    messages.forEach { message ->
        val day = DateFormats.dayKey(message.date)
        if (lastDay != day) {
            if (!firstIndicator || !skipFirstIndicator) {
                result += MessageListItem.DayIndicator(
                    message.date,
                    DateFormats.dayLabel(
                        message.date,
                        nowMillis,
                        locale = locale,
                        todayLabel = todayLabel,
                        yesterdayLabel = yesterdayLabel,
                    ),
                )
            }
            lastDay = day
            firstIndicator = false
        }
        result += MessageListItem.MessageItem(message)
    }
    return result
}
