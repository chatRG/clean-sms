package com.praveenpuglia.cleansms.ui.newmessage

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.praveenpuglia.cleansms.ContactSuggestion
import com.praveenpuglia.cleansms.R
import com.praveenpuglia.cleansms.ui.ContactAvatar
import com.praveenpuglia.cleansms.ui.ComposerBar
import com.praveenpuglia.cleansms.ui.EmptyStateCompact
import com.praveenpuglia.cleansms.ui.SmsCounterLabel
import com.praveenpuglia.cleansms.ui.adaptive.readableWidth
import com.praveenpuglia.cleansms.ui.components.AppIconButton
import com.praveenpuglia.cleansms.ui.components.ScreenHeader
import com.praveenpuglia.cleansms.ui.quickEffectsSpec
import com.praveenpuglia.cleansms.ui.rowClickable
import com.praveenpuglia.cleansms.ui.snappyEffectsSpec
import com.praveenpuglia.cleansms.ui.theme.Spacing
import kotlinx.coroutines.flow.collectLatest

object NewMessageTestTags {
    const val BODY = "new_message_body"
    const val RECIPIENT_INPUT = "new_message_recipient_input"
    const val SEND = "new_message_send"
    const val COUNTER = "new_message_counter"
    const val PARTS = "new_message_parts"
    const val RECIPIENTS = "new_message_recipients"
}

data class SmsCounter(
    val counterText: String,
    val partsText: String? = null,
    val nearLimit: Boolean = false,
)

fun smsCounter(text: String): SmsCounter {
    val unicode = text.any { it !in GSM_BASIC && it !in GSM_EXTENDED }
    val singleLimit = if (unicode) 70 else 160
    val multipartLimit = if (unicode) 67 else 153
    // GSM extended characters (€, [, ], {, }, ...) take two of the 160 slots: an escape plus the character.
    // ponytail: ignores that the pair is never split across parts, which can make the last part one slot off.
    val units = if (unicode) text.length else text.length + text.count { it in GSM_EXTENDED }
    if (text.isEmpty()) return SmsCounter("0 / $singleLimit")
    if (units <= singleLimit) {
        return SmsCounter(
            counterText = "$units / $singleLimit",
            nearLimit = units > singleLimit * 0.9,
        )
    }

    val parts = ((units - 1) / multipartLimit) + 1
    val usedInCurrentPart = ((units - 1) % multipartLimit) + 1
    return SmsCounter(
        counterText = (multipartLimit - usedInCurrentPart).toString(),
        partsText = "$parts SMS",
    )
}

private const val GSM_BASIC = "@£\$¥èéùìòÇ\nØø\rÅåΔ_ΦΓΛΩΠΨΣΘΞ ÆæßÉ !\"#¤%&'()*+,-./0123456789:;<=>?¡ABCDEFGHIJKLMNOPQRSTUVWXYZÄÖÑÜ§¿abcdefghijklmnopqrstuvwxyzäöñüà"
private const val GSM_EXTENDED = "^{}\\[~]|€"

@Composable
fun NewMessageScreen(
    recipients: List<ContactSuggestion>,
    recipientQuery: String,
    message: String,
    suggestions: List<ContactSuggestion>,
    counter: SmsCounter,
    selectedSimNumber: Int?,
    showSimSelector: Boolean,
    onBack: () -> Unit,
    onRecipientQueryChange: (String) -> Unit,
    onRecipientSelected: (ContactSuggestion) -> Unit,
    onRecipientRemoved: (ContactSuggestion) -> Unit,
    onRemoveLastRecipient: () -> Boolean,
    onMessageChange: (String) -> Unit,
    onSimToggle: () -> Unit,
    onSend: () -> Unit,
) {
    val bodyFocus = remember { FocusRequester() }
    val recipientFocus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current

    LaunchedEffect(Unit) {
        // A forwarded or shared message already has its text, so the next thing to look at is the body;
        // a fresh new message starts at its recipient.
        if (message.isNotEmpty()) bodyFocus.requestFocus() else recipientFocus.requestFocus()
        keyboard?.show()
    }

    Surface(color = MaterialTheme.colorScheme.background) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .imePadding(),
            contentAlignment = Alignment.TopCenter,
        ) {
            // One reading column on tablets: the header, the recipient row and the composer share its edges
            Column(Modifier.fillMaxHeight().readableWidth()) {
                ScreenHeader(
                    title = stringResource(R.string.new_message_title),
                    onBack = onBack,
                )

                RecipientRow(
                    recipients = recipients,
                    recipientQuery = recipientQuery,
                    recipientFocus = recipientFocus,
                    onRecipientQueryChange = onRecipientQueryChange,
                    onRemoveLastRecipient = onRemoveLastRecipient,
                    onRecipientRemoved = onRecipientRemoved,
                    onEditRecipients = {
                        recipientFocus.requestFocus()
                        keyboard?.show()
                    },
                )

                Box(Modifier.weight(1f).fillMaxWidth()) {
                    if (recipientQuery.isNotBlank()) {
                        if (suggestions.isEmpty()) {
                            NoMatchesRow(recipientQuery)
                        } else {
                            Column(Modifier.fillMaxSize()) {
                                Text(
                                    stringResource(R.string.exp_thread_suggestions_label),
                                    style = MaterialTheme.typography.labelLargeEmphasized,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(start = Spacing.Page, end = Spacing.Page, top = Spacing.Md, bottom = Spacing.Xs),
                                )
                                LazyColumn(Modifier.fillMaxSize()) {
                                    items(
                                        items = suggestions,
                                        key = { "${it.contactId}:${it.phoneNumber}:${it.isRawNumber}" },
                                    ) { contact ->
                                        ContactSuggestionRow(contact) {
                                            onRecipientSelected(contact)
                                            recipientFocus.requestFocus()
                                            keyboard?.show()
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        RecipientGuidance()
                    }
                }

                ComposerBar(
                    // Only while there's something typed, like the thread's composer
                    lip = if (message.isEmpty()) null else {
                        { SmsCounterLabel(counter, NewMessageTestTags.COUNTER, NewMessageTestTags.PARTS) }
                    },
                    simSlot = selectedSimNumber?.takeIf { showSimSelector },
                    onSimToggle = onSimToggle,
                    sendEnabled = message.isNotBlank() && recipients.isNotEmpty(),
                    onSend = onSend,
                    sendTestTag = NewMessageTestTags.SEND,
                ) {
                    MessageField(
                        message = message,
                        onMessageChange = onMessageChange,
                        focus = bodyFocus,
                    )
                }
            }
        }
    }
}

/** The message body, inside the composer's pill. */
@Composable
private fun RowScope.MessageField(
    message: String,
    onMessageChange: (String) -> Unit,
    focus: FocusRequester,
) {
    val hint = stringResource(R.string.thread_message_hint)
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
            .focusRequester(focus)
            .semantics { contentDescription = hint }
            .testTag(NewMessageTestTags.BODY),
        decorationBox = { input ->
            Box(contentAlignment = Alignment.CenterStart) {
                if (message.isEmpty()) {
                    Text(
                        text = hint,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                input()
            }
        },
    )
}

/** "To:", the recipient chips and the recipient input, inside one visible tonal field under the header. */
@Composable
private fun RecipientRow(
    recipients: List<ContactSuggestion>,
    recipientQuery: String,
    recipientFocus: FocusRequester,
    onRecipientQueryChange: (String) -> Unit,
    onRemoveLastRecipient: () -> Boolean,
    onRecipientRemoved: (ContactSuggestion) -> Unit,
    onEditRecipients: () -> Unit,
) {
    val addRecipientHint = stringResource(R.string.new_message_add_recipient)
    val placeholder = stringResource(R.string.exp_thread_recipient_hint)
    val scroll = rememberScrollState()
    // Show the newest chip and the input after it: follow the row's end whenever its width changes.
    LaunchedEffect(scroll) { snapshotFlow { scroll.maxValue }.collectLatest { scroll.animateScrollTo(it, snappyEffectsSpec()) } }
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val colors = MaterialTheme.colorScheme
    val colorSpec = quickEffectsSpec<Color>()
    val container by animateColorAsState(
        if (focused) colors.surfaceContainerHighest else colors.surfaceContainerHigh,
        colorSpec,
        label = "recipientField",
    )
    val border by animateColorAsState(
        if (focused) colors.primary else colors.outlineVariant,
        colorSpec,
        label = "recipientBorder",
    )
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.Page, vertical = Spacing.Xs),
        shape = MaterialTheme.shapes.extraLarge,
        color = container,
        border = BorderStroke(width = if (focused) 2.dp else 1.dp, color = border),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = Spacing.Lg, end = Spacing.Xs, top = Spacing.Xs, bottom = Spacing.Xs)
                .heightIn(min = 48.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                stringResource(R.string.new_message_to),
                color = colors.onSurfaceVariant,
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1,
                modifier = Modifier.padding(end = Spacing.Sm),
            )
            // Only the chips and the input scroll; the "To:" label stays put
            Row(
                modifier = Modifier
                    .weight(1f)
                    .horizontalScroll(scroll)
                    .testTag(NewMessageTestTags.RECIPIENTS),
                horizontalArrangement = Arrangement.spacedBy(Spacing.Sm),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                recipients.forEach { recipient ->
                    RecipientChip(
                        recipient = recipient,
                        onBodyClick = onEditRecipients,
                        onRemove = { onRecipientRemoved(recipient) },
                    )
                }
                BasicTextField(
                    value = recipientQuery,
                    onValueChange = onRecipientQueryChange,
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyMedium.copy(color = colors.onSurface),
                    cursorBrush = SolidColor(colors.primary),
                    interactionSource = interaction,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    modifier = Modifier
                        .widthIn(min = 96.dp)
                        .heightIn(min = 48.dp)
                        .focusRequester(recipientFocus)
                        .onPreviewKeyEvent {
                            it.type == KeyEventType.KeyDown &&
                                it.key == Key.Backspace &&
                                onRemoveLastRecipient()
                        }
                        .semantics { contentDescription = addRecipientHint }
                        .testTag(NewMessageTestTags.RECIPIENT_INPUT),
                    decorationBox = { input ->
                        Box(contentAlignment = Alignment.CenterStart) {
                            if (recipientQuery.isEmpty()) {
                                Text(
                                    placeholder,
                                    color = colors.onSurfaceVariant,
                                    style = MaterialTheme.typography.bodyMedium,
                                    maxLines = 1,
                                )
                            }
                            input()
                        }
                    },
                )
            }
        }
    }
}

/**
 * A recipient chip. Its body only returns the caret to the recipient field so typing can go on;
 * the recipient leaves through the trailing ×, which is its own accessible target.
 */
@Composable
private fun RecipientChip(
    recipient: ContactSuggestion,
    onBodyClick: () -> Unit,
    onRemove: () -> Unit,
) {
    val label = if (recipient.isRawNumber) recipient.phoneNumber else recipient.name
    Surface(
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.secondaryContainer,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Row(
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .rowClickable(
                        onClick = onBodyClick,
                        onClickLabel = stringResource(R.string.new_message_add_recipient),
                    )
                    .padding(start = Spacing.Sm, end = Spacing.Xs),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.Sm),
            ) {
                ContactAvatar(
                    label = recipient.name,
                    photoUri = recipient.photoUri,
                    size = 24.dp,
                    background = MaterialTheme.colorScheme.primary,
                    foreground = MaterialTheme.colorScheme.onPrimary,
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            AppIconButton(onClick = onRemove) {
                Icon(
                    painter = painterResource(R.drawable.ic_close),
                    contentDescription = stringResource(R.string.new_message_remove_recipient, label),
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

@Composable
private fun NoMatchesRow(query: String) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(top = Spacing.Xxl, start = Spacing.Page, end = Spacing.Page),
        contentAlignment = Alignment.TopCenter,
    ) {
        EmptyStateCompact(
            title = stringResource(R.string.new_message_no_matches, query),
            body = stringResource(R.string.exp_thread_no_matches_body),
            icon = R.drawable.ic_search,
        )
    }
}

@Composable
private fun RecipientGuidance() {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(top = Spacing.Xxl, start = Spacing.Page, end = Spacing.Page),
        contentAlignment = Alignment.TopCenter,
    ) {
        EmptyStateCompact(
            title = stringResource(R.string.exp_thread_recipient_empty_title),
            body = stringResource(R.string.exp_thread_recipient_empty_body),
            icon = R.drawable.ic_chat,
            modifier = Modifier.padding(top = Spacing.Lg),
        )
    }
}

@Composable
private fun ContactSuggestionRow(contact: ContactSuggestion, onClick: () -> Unit) {
    val label = if (contact.isRawNumber) contact.phoneNumber else contact.name
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .rowClickable(
                onClick = onClick,
                onClickLabel = stringResource(R.string.new_message_select_recipient, label),
            )
            .padding(horizontal = Spacing.Page, vertical = Spacing.Sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.Md),
    ) {
        ContactAvatar(
            label = contact.name,
            photoUri = contact.photoUri,
            size = 48.dp,
            background = MaterialTheme.colorScheme.primary,
            foreground = MaterialTheme.colorScheme.onPrimary,
        )
        Column(Modifier.weight(1f)) {
            Text(
                text = if (contact.isRawNumber) {
                    stringResource(R.string.new_message_send_to, contact.phoneNumber)
                } else {
                    contact.name
                },
                style = MaterialTheme.typography.bodyLargeEmphasized,
            )
            Text(
                contact.phoneNumber,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        // The row itself is the target; this is just its visual affordance
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.secondaryContainer,
        ) {
            Icon(
                painterResource(R.drawable.ic_add),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier
                    .padding(Spacing.Sm)
                    .size(20.dp),
            )
        }
    }
}
