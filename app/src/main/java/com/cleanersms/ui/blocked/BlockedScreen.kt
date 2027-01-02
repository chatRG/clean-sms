package com.cleanersms.ui.blocked

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.cleanersms.R
import com.cleanersms.ThreadItem
import com.cleanersms.blocklist.BlockListImportUi
import com.cleanersms.ui.EmptyState
import com.cleanersms.ui.components.ScreenHeader
import com.cleanersms.ui.inbox.InboxAvatar
import com.cleanersms.ui.quickEffectsSpec
import com.cleanersms.ui.rowClickable
import com.cleanersms.ui.snappyEffectsSpec
import com.cleanersms.ui.snappySpatialSpec
import com.cleanersms.ui.theme.Spacing

/** A conversation with a blocked sender, or just the sender when it has none. */
data class BlockedItem(val address: String, val name: String, val thread: ThreadItem?)

object BlockedTestTags {
    const val IMPORT = "blocked_import"
    const val IMPORT_SHEET = "blocked_import_sheet"
    const val IMPORT_FROM_PHONE = "blocked_import_from_phone"
    const val IMPORT_PASTE = "blocked_import_paste"
    const val IMPORT_FILE = "blocked_import_file"
    const val IMPORT_PASTE_FIELD = "blocked_import_paste_field"
    const val IMPORT_CONFIRM = "blocked_import_confirm"
    const val IMPORT_PASTE_INSTEAD = "blocked_import_paste_instead"
    const val IMPORT_SUMMARY = "blocked_import_summary"
    const val IMPORT_ERROR = "blocked_import_error"
    fun row(address: String) = "blocked_$address"
    fun unblock(address: String) = "blocked_unblock_$address"
}

@Composable
fun BlockedScreen(
    items: List<BlockedItem>?,
    onOpen: (ThreadItem) -> Unit,
    onUnblock: (BlockedItem) -> Unit,
    onBack: () -> Unit,
    importState: BlockListImportUi = BlockListImportUi.Hidden,
    onOpenImport: () -> Unit = {},
    onCloseImport: () -> Unit = {},
    onImportFromPhone: () -> Unit = {},
    onChoosePaste: () -> Unit = {},
    onPasteChange: (String) -> Unit = {},
    onPickFile: () -> Unit = {},
    onConfirmImport: () -> Unit = {},
) {
    Surface(color = MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxSize().safeDrawingPadding()) {
            ScreenHeader(
                title = stringResource(R.string.blocked_title),
                onBack = onBack,
                actions = {
                    TextButton(
                        onClick = onOpenImport,
                        shapes = ButtonDefaults.shapes(),
                        contentPadding = PaddingValues(horizontal = Spacing.Md, vertical = Spacing.Sm),
                        modifier = Modifier.heightIn(min = 48.dp).testTag(BlockedTestTags.IMPORT),
                    ) {
                        Text(stringResource(R.string.blocklist_import_action), style = MaterialTheme.typography.labelLarge)
                    }
                },
            )
            when {
                items == null -> Unit // still loading
                items.isEmpty() -> EmptyState(R.drawable.ic_block, stringResource(R.string.blocked_empty_title), stringResource(R.string.blocked_empty_body))
                else -> LazyColumn(contentPadding = PaddingValues(top = Spacing.Xs, bottom = Spacing.Xxl), modifier = Modifier.fillMaxSize().padding(horizontal = Spacing.Sm)) {
                    items(items, key = { it.thread?.threadId ?: it.address }) { item ->
                        BlockedRow(
                            item,
                            onOpen,
                            onUnblock,
                            Modifier.animateItem(
                                fadeInSpec = snappyEffectsSpec(),
                                placementSpec = snappySpatialSpec(),
                                fadeOutSpec = quickEffectsSpec(),
                            ),
                        )
                    }
                }
            }
        }
    }
    BlockListImportSheet(
        state = importState,
        onDismiss = onCloseImport,
        onFromPhone = onImportFromPhone,
        onPaste = onChoosePaste,
        onPasteChange = onPasteChange,
        onPickFile = onPickFile,
        onConfirm = onConfirmImport,
    )
}

@Composable
private fun BlockedRow(item: BlockedItem, onOpen: (ThreadItem) -> Unit, onUnblock: (BlockedItem) -> Unit, modifier: Modifier) {
    val openLabel = stringResource(R.string.blocked_open_conversation)
    Row(
        modifier.fillMaxWidth().clip(MaterialTheme.shapes.large)
            .rowClickable(
                onClick = { item.thread?.let(onOpen) ?: Unit },
                onClickLabel = openLabel,
                enabled = item.thread != null,
            )
            .heightIn(min = 72.dp)
            .padding(horizontal = Spacing.Md, vertical = Spacing.Md)
            .testTag(BlockedTestTags.row(item.address)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        InboxAvatar(
            item.name, item.thread?.contactPhotoUri, unread = item.thread?.hasUnread == true, selected = false, spam = false,
            enabled = item.thread != null, onClick = null, onLongClick = null,
        )
        Column(Modifier.weight(1f)) {
            Text(item.name, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                item.thread?.snippet?.trim() ?: stringResource(R.string.blocked_no_messages),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        TextButton(
            onClick = { onUnblock(item) },
            shapes = ButtonDefaults.shapes(),
            modifier = Modifier.padding(start = Spacing.Sm).heightIn(min = 48.dp).testTag(BlockedTestTags.unblock(item.address)),
        ) {
            Text(stringResource(R.string.sender_unblock))
        }
    }
}
