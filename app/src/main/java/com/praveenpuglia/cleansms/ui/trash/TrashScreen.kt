package com.praveenpuglia.cleansms.ui.trash

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.praveenpuglia.cleansms.AvatarColorResolver
import com.praveenpuglia.cleansms.Message
import com.praveenpuglia.cleansms.R
import com.praveenpuglia.cleansms.Trash
import com.praveenpuglia.cleansms.TrashEntry
import com.praveenpuglia.cleansms.ui.ContactAvatar
import com.praveenpuglia.cleansms.ui.EmptyState
import com.praveenpuglia.cleansms.ui.SelectableRowSurface
import com.praveenpuglia.cleansms.ui.SelectionHeader
import com.praveenpuglia.cleansms.ui.SelectionToolbar
import com.praveenpuglia.cleansms.ui.components.AppIconButton
import com.praveenpuglia.cleansms.ui.components.ScreenHeader
import com.praveenpuglia.cleansms.ui.inbox.InboxAvatar
import com.praveenpuglia.cleansms.ui.quickEffectsSpec
import com.praveenpuglia.cleansms.ui.rowClickable
import com.praveenpuglia.cleansms.ui.snappyEffectsSpec
import com.praveenpuglia.cleansms.ui.snappySpatialSpec
import com.praveenpuglia.cleansms.ui.thread.MessagePreview
import com.praveenpuglia.cleansms.ui.theme.Spacing

data class TrashItem(val entry: TrashEntry, val name: String, val photoUri: String?, val daysLeft: Int)

class OpenedTrash(val item: TrashItem, val messages: List<Message>, val starredIds: Set<Long>)

object TrashTestTags {
    const val PREVIEW = "trash_preview"
    const val PREVIEW_RESTORE = "trash_preview_restore"
    const val PREVIEW_DELETE = "trash_preview_delete"
    const val RESTORE = "trash_restore"
    const val DELETE = "trash_delete"
    const val DELETE_CONFIRM = "trash_delete_confirm"
    fun entry(id: Long) = "trash_entry_$id"
}

/** Tap an entry to see its messages; tap and hold to select, as in the inbox. */
@Composable
fun TrashScreen(
    items: List<TrashItem>?,
    opened: OpenedTrash?,
    onOpen: (TrashItem) -> Unit,
    onClose: () -> Unit,
    onBack: () -> Unit,
    onRestore: (Set<Long>) -> Unit,
    onDeleteForever: (Set<Long>) -> Unit,
) {
    var selectedIds by rememberSaveable { mutableStateOf(emptySet<Long>()) }
    val all = remember(items) { items.orEmpty().mapTo(HashSet()) { it.entry.id } }
    val selected = remember(all, selectedIds) { selectedIds.filterTo(HashSet()) { it in all } }
    val selecting = selected.isNotEmpty()
    fun toggle(id: Long) {
        selectedIds = if (id in selected) selected - id else selected + id
    }
    BackHandler(enabled = selecting) { selectedIds = emptySet() }

    var pendingDelete by remember { mutableStateOf<Set<Long>?>(null) }
    opened?.let {
        PreviewSheet(it, onClose, onRestore = { onRestore(setOf(it.item.entry.id)) }, onDelete = { pendingDelete = setOf(it.item.entry.id) })
    }
    pendingDelete?.let { ids ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            icon = {
                Icon(
                    painterResource(R.drawable.ic_delete),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                )
            },
            title = { Text(stringResource(R.string.trash_delete_title)) },
            text = { Text(stringResource(R.string.trash_delete_body)) },
            confirmButton = {
                Button(
                    onClick = {
                        pendingDelete = null
                        selectedIds = emptySet()
                        onDeleteForever(ids)
                    },
                    shapes = ButtonDefaults.shapes(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer,
                        contentColor = MaterialTheme.colorScheme.onErrorContainer,
                    ),
                    modifier = Modifier.testTag(TrashTestTags.DELETE_CONFIRM),
                ) { Text(stringResource(R.string.trash_delete_forever)) }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }, shapes = ButtonDefaults.shapes()) {
                    Text(stringResource(R.string.dialog_delete_negative))
                }
            },
        )
    }
    Surface(color = MaterialTheme.colorScheme.background) {
        Box(Modifier.fillMaxSize().safeDrawingPadding()) {
            Column(Modifier.fillMaxSize()) {
                if (selecting) {
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(horizontal = Spacing.Md, vertical = Spacing.Md),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        SelectionHeader(
                            selectionCount = selected.size,
                            onExitSelection = { selectedIds = emptySet() },
                            title = {},
                            actions = {},
                        )
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                } else {
                    ScreenHeader(title = stringResource(R.string.trash_title), onBack = onBack)
                }
                when {
                    items == null -> Unit // still loading
                    items.isEmpty() -> EmptyState(R.drawable.ic_delete, stringResource(R.string.trash_empty_title), stringResource(R.string.trash_empty_body, Trash.KEEP_DAYS))
                    else -> LazyColumn(contentPadding = PaddingValues(top = Spacing.Xs, bottom = 112.dp), modifier = Modifier.fillMaxSize().padding(horizontal = Spacing.Sm)) {
                        item(key = "note") {
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                shape = MaterialTheme.shapes.medium,
                                modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.Xs, vertical = Spacing.Xs),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(Spacing.Sm),
                                    modifier = Modifier.padding(horizontal = Spacing.Md, vertical = Spacing.Sm),
                                ) {
                                    Icon(
                                        painterResource(R.drawable.ic_info),
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Text(
                                        stringResource(R.string.trash_note, Trash.KEEP_DAYS),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                            }
                        }
                        items(items, key = { it.entry.id }) { item ->
                            val id = item.entry.id
                            Box(
                                Modifier.animateItem(
                                    fadeInSpec = snappyEffectsSpec(),
                                    placementSpec = snappySpatialSpec(),
                                    fadeOutSpec = quickEffectsSpec(),
                                )
                            ) {
                                TrashRow(item, id in selected, onClick = { if (selecting) toggle(id) else onOpen(item) }, onLongClick = { selectedIds = selected + id })
                            }
                        }
                    }
                }
            }
            Box(Modifier.fillMaxSize().padding(Spacing.Lg)) {
                SelectionToolbar(
                    visible = selecting,
                    allSelected = selected.size == all.size,
                    onSelectAll = { selectedIds = if (selected.size == all.size) emptySet() else all },
                    modifier = Modifier.align(Alignment.BottomCenter),
                ) {
                    AppIconButton(
                        onClick = {
                            onRestore(selected)
                            selectedIds = emptySet()
                        },
                        icon = painterResource(R.drawable.ic_restore_from_trash),
                        contentDescription = stringResource(R.string.trash_restore),
                        modifier = Modifier.testTag(TrashTestTags.RESTORE),
                        enabled = selecting,
                    )
                    AppIconButton(
                        onClick = { pendingDelete = selected },
                        icon = painterResource(R.drawable.ic_delete),
                        contentDescription = stringResource(R.string.trash_delete_forever),
                        modifier = Modifier.testTag(TrashTestTags.DELETE),
                        enabled = selecting,
                        tint = MaterialTheme.colorScheme.error,
                    )
                }
            }
        }
    }
}

@Composable
private fun TrashRow(item: TrashItem, selected: Boolean, onClick: () -> Unit, onLongClick: () -> Unit) {
    SelectableRowSurface(selected) {
        Row(
            Modifier
                .fillMaxWidth()
                .rowClickable(onClick = onClick, onLongClick = onLongClick)
                .semantics { this.selected = selected }
                .heightIn(min = 72.dp)
                .padding(horizontal = Spacing.Md, vertical = Spacing.Md)
                .testTag(TrashTestTags.entry(item.entry.id)),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            InboxAvatar(item.name, item.photoUri, item.entry.hasUnread, selected, spam = false, enabled = true, onClick = null, onLongClick = null)
            Column(Modifier.weight(1f)) {
                Text(item.name, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    item.entry.snippet.trim(),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                val daysLeft = pluralStringResource(R.plurals.trash_days_left, item.daysLeft, item.daysLeft)
                Row(Modifier.padding(top = Spacing.Xs), verticalAlignment = Alignment.CenterVertically) {
                    if (item.entry.isConversation) {
                        Icon(
                            painterResource(R.drawable.ic_forum),
                            contentDescription = stringResource(R.string.trash_conversation),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(end = Spacing.Xs).size(16.dp),
                        )
                    }
                    Text(
                        if (item.entry.isConversation) {
                            stringResource(R.string.trash_conversation_detail, pluralStringResource(R.plurals.trash_message_count, item.entry.count, item.entry.count), daysLeft)
                        } else {
                            daysLeft
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

/** The entry as a small conversation, to decide from. The buttons stay put below the scrolling messages. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PreviewSheet(opened: OpenedTrash, onClose: () -> Unit, onRestore: () -> Unit, onDelete: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        val name = opened.item.name
        val context = LocalContext.current
        val (background, foreground) = remember(name) { AvatarColorResolver.resolve(context, name) }
        Row(
            Modifier.padding(start = Spacing.Xl, end = Spacing.Xl, top = Spacing.Xs, bottom = Spacing.Md),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.Md),
        ) {
            ContactAvatar(name, opened.item.photoUri, 48.dp, Color(background), Color(foreground))
            Text(name, style = MaterialTheme.typography.titleLargeEmphasized, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        MessagePreview(
            opened.messages,
            opened.starredIds,
            Modifier.weight(1f, fill = false).fillMaxWidth().padding(horizontal = Spacing.Md).testTag(TrashTestTags.PREVIEW),
        )
        Row(Modifier.fillMaxWidth().padding(horizontal = Spacing.Xl, vertical = Spacing.Lg), horizontalArrangement = Arrangement.spacedBy(Spacing.Md)) {
            OutlinedButton(
                onClick = onDelete,
                shapes = ButtonDefaults.shapes(),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag(TrashTestTags.PREVIEW_DELETE),
            ) { Text(stringResource(R.string.trash_delete_forever)) }
            Button(
                onClick = onRestore,
                shapes = ButtonDefaults.shapes(),
                modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag(TrashTestTags.PREVIEW_RESTORE),
            ) { Text(stringResource(R.string.trash_restore)) }
        }
    }
}
