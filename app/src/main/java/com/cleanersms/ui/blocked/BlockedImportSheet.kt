@file:OptIn(ExperimentalMaterial3Api::class)

package com.cleanersms.ui.blocked

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.cleanersms.R
import com.cleanersms.blocklist.BlockListImport
import com.cleanersms.blocklist.BlockListImportUi
import com.cleanersms.blocklist.ImportFailure
import com.cleanersms.blocklist.ImportSource
import com.cleanersms.ui.rowClickable
import com.cleanersms.ui.theme.Spacing

/**
 * The Blocked screen's import sheet: pick where the list comes from (this phone's shared blocked
 * numbers, a pasted list or a text/CSV file), then review the counts before adding the new senders.
 */
@Composable
fun BlockListImportSheet(
    state: BlockListImportUi,
    onDismiss: () -> Unit,
    onFromPhone: () -> Unit,
    onPaste: () -> Unit,
    onPasteChange: (String) -> Unit,
    onPickFile: () -> Unit,
    onConfirm: () -> Unit,
) {
    if (state is BlockListImportUi.Hidden) return
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        val pasting = state is BlockListImportUi.Paste
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (pasting) Modifier.imePadding() else Modifier)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Spacing.Xl)
                .padding(bottom = Spacing.Xl)
                .testTag(BlockedTestTags.IMPORT_SHEET),
        ) {
            when (state) {
                BlockListImportUi.Hidden -> Unit
                BlockListImportUi.Options -> OptionsPage(onFromPhone, onPaste, onPickFile)
                is BlockListImportUi.Paste -> PastePage(state, onPasteChange, onConfirm, onDismiss)
                is BlockListImportUi.Review -> ReviewPage(state, onPaste, onPickFile, onConfirm, onDismiss)
            }
        }
    }
}

@Composable
private fun OptionsPage(onFromPhone: () -> Unit, onPaste: () -> Unit, onPickFile: () -> Unit) {
    Text(stringResource(R.string.blocklist_import_title), style = MaterialTheme.typography.titleLargeEmphasized)
    Text(
        stringResource(R.string.blocklist_import_body),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = Spacing.Xs),
    )
    Column(Modifier.fillMaxWidth().padding(top = Spacing.Md)) {
        ImportOptionRow(
            icon = R.drawable.ic_block,
            title = stringResource(R.string.blocklist_import_from_phone),
            summary = stringResource(R.string.blocklist_import_from_phone_summary),
            testTag = BlockedTestTags.IMPORT_FROM_PHONE,
            onClick = onFromPhone,
        )
        OptionDivider()
        ImportOptionRow(
            icon = R.drawable.ic_copy,
            title = stringResource(R.string.blocklist_import_paste),
            summary = stringResource(R.string.blocklist_import_paste_summary),
            testTag = BlockedTestTags.IMPORT_PASTE,
            onClick = onPaste,
        )
        OptionDivider()
        ImportOptionRow(
            icon = R.drawable.ic_backup_restore,
            title = stringResource(R.string.blocklist_import_file),
            summary = stringResource(R.string.blocklist_import_file_summary),
            testTag = BlockedTestTags.IMPORT_FILE,
            onClick = onPickFile,
        )
    }
}

@Composable
private fun OptionDivider() {
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
}

@Composable
private fun ImportOptionRow(
    @DrawableRes icon: Int,
    title: String,
    summary: String,
    testTag: String,
    onClick: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.Md),
        modifier = Modifier
            .fillMaxWidth()
            .testTag(testTag)
            .rowClickable(onClick = onClick, onClickLabel = title)
            .heightIn(min = 64.dp)
            .padding(vertical = Spacing.Md),
    ) {
        Icon(
            painterResource(icon),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(24.dp),
        )
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(
                summary,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = Spacing.Xxs),
            )
        }
    }
}

@Composable
private fun PastePage(
    state: BlockListImportUi.Paste,
    onPasteChange: (String) -> Unit,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    Text(stringResource(R.string.blocklist_import_paste), style = MaterialTheme.typography.titleLargeEmphasized)
    Text(
        stringResource(R.string.blocklist_import_paste_help),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = Spacing.Xs),
    )
    OutlinedTextField(
        value = state.text,
        onValueChange = onPasteChange,
        modifier = Modifier.fillMaxWidth().padding(top = Spacing.Md).testTag(BlockedTestTags.IMPORT_PASTE_FIELD),
        placeholder = {
            Text(
                stringResource(R.string.blocklist_import_paste_hint),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
        minLines = 4,
        maxLines = 8,
        shape = MaterialTheme.shapes.medium,
        textStyle = MaterialTheme.typography.bodyLarge,
    )
    if (state.text.isNotBlank()) {
        SummaryLine(state.plan, Modifier.padding(top = Spacing.Md))
        ImportHint(state.plan)
    }
    SheetActions(plan = state.plan, onDismiss = onDismiss, onConfirm = onConfirm)
}

@Composable
private fun ReviewPage(
    state: BlockListImportUi.Review,
    onPaste: () -> Unit,
    onPickFile: () -> Unit,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sourceLabel = stringResource(
        when (state.source) {
            ImportSource.PHONE -> R.string.blocklist_import_from_phone
            ImportSource.FILE -> R.string.blocklist_import_file
            ImportSource.PASTE -> R.string.blocklist_import_paste
        },
    )
    Text(sourceLabel, style = MaterialTheme.typography.titleLargeEmphasized)
    val failure = state.failure
    val plan = state.plan
    when {
        state.loading -> LoadingRow(
            stringResource(
                if (state.source == ImportSource.FILE) R.string.blocklist_import_reading_file else R.string.blocklist_import_reading_phone,
            ),
        )
        failure != null -> FailureContent(failure, state.source, onPaste, onPickFile, onDismiss)
        plan == null -> Unit
        plan.valid == 0 && plan.invalid == 0 -> EmptySourceContent(state.source, onPaste, onPickFile, onDismiss)
        else -> {
            Text(
                stringResource(
                    if (state.source == ImportSource.FILE) R.string.blocklist_import_file_note else R.string.blocklist_import_phone_note,
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = Spacing.Xs),
            )
            SummaryLine(plan, Modifier.padding(top = Spacing.Md))
            ImportHint(plan)
            SheetActions(plan = plan, onDismiss = onDismiss, onConfirm = onConfirm)
        }
    }
}

@Composable
private fun LoadingRow(text: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.Md),
        modifier = Modifier.padding(top = Spacing.Lg),
    ) {
        LoadingIndicator(Modifier.size(32.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun EmptySourceContent(
    source: ImportSource,
    onPaste: () -> Unit,
    onPickFile: () -> Unit,
    onDismiss: () -> Unit,
) {
    Text(
        stringResource(
            if (source == ImportSource.PHONE) R.string.blocklist_import_empty_phone else R.string.blocklist_import_empty_file,
        ),
        style = MaterialTheme.typography.bodyLarge,
        modifier = Modifier.padding(top = Spacing.Md),
    )
    if (source == ImportSource.PHONE) {
        Text(
            stringResource(R.string.blocklist_import_empty_phone_body),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = Spacing.Xs),
        )
        StackedActions(
            primaryLabel = stringResource(R.string.blocklist_import_paste_instead),
            onPrimary = onPaste,
            secondaryLabel = stringResource(R.string.blocklist_import_close),
            onSecondary = onDismiss,
        )
    } else {
        Column(
            modifier = Modifier.fillMaxWidth().padding(top = Spacing.Xl),
            verticalArrangement = Arrangement.spacedBy(Spacing.Sm),
            horizontalAlignment = Alignment.End,
        ) {
            OutlinedButton(
                onClick = onPickFile,
                shapes = ButtonDefaults.shapes(),
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            ) {
                Text(stringResource(R.string.blocklist_import_choose_another_file))
            }
            TextButton(
                onClick = onDismiss,
                shapes = ButtonDefaults.shapes(),
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Text(stringResource(R.string.blocklist_import_close))
            }
        }
    }
}

@Composable
private fun FailureContent(
    failure: ImportFailure,
    source: ImportSource,
    onPaste: () -> Unit,
    onPickFile: () -> Unit,
    onDismiss: () -> Unit,
) {
    Text(
        stringResource(
            when (failure) {
                ImportFailure.NOT_DEFAULT_SMS -> R.string.blocklist_import_failed_not_default
                ImportFailure.PERMISSION -> R.string.blocklist_import_failed_permission
                ImportFailure.UNAVAILABLE -> R.string.blocklist_import_failed_unavailable
                ImportFailure.FILE_UNREADABLE -> R.string.blocklist_import_failed_file_unreadable
                ImportFailure.FILE_TOO_LARGE -> R.string.blocklist_import_failed_file_large
            },
        ),
        style = MaterialTheme.typography.bodyLarge,
        modifier = Modifier.padding(top = Spacing.Md).testTag(BlockedTestTags.IMPORT_ERROR),
    )
    Column(
        modifier = Modifier.fillMaxWidth().padding(top = Spacing.Xl),
        verticalArrangement = Arrangement.spacedBy(Spacing.Sm),
        horizontalAlignment = Alignment.End,
    ) {
        Button(
            onClick = onPaste,
            shapes = ButtonDefaults.shapes(),
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag(BlockedTestTags.IMPORT_PASTE_INSTEAD),
        ) {
            Text(stringResource(R.string.blocklist_import_paste_instead))
        }
        if (source == ImportSource.FILE) {
            OutlinedButton(
                onClick = onPickFile,
                shapes = ButtonDefaults.shapes(),
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            ) {
                Text(stringResource(R.string.blocklist_import_choose_another_file))
            }
        }
        TextButton(
            onClick = onDismiss,
            shapes = ButtonDefaults.shapes(),
            modifier = Modifier.heightIn(min = 48.dp),
        ) {
            Text(stringResource(R.string.blocklist_import_close))
        }
    }
}

@Composable
private fun SheetActions(plan: BlockListImport.Plan, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    val canConfirm = plan.add.isNotEmpty() || plan.skipped > 0
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = Spacing.Xl),
        horizontalArrangement = Arrangement.spacedBy(Spacing.Sm, Alignment.End),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TextButton(
            onClick = onDismiss,
            shapes = ButtonDefaults.shapes(),
            modifier = Modifier.heightIn(min = 48.dp),
        ) {
            Text(stringResource(R.string.dialog_delete_negative))
        }
        Button(
            onClick = onConfirm,
            enabled = canConfirm,
            shapes = ButtonDefaults.shapes(),
            modifier = Modifier.heightIn(min = 48.dp).testTag(BlockedTestTags.IMPORT_CONFIRM),
        ) {
            Text(
                if (plan.add.isNotEmpty()) {
                    pluralStringResource(R.plurals.blocklist_import_confirm, plan.add.size, plan.add.size)
                } else {
                    stringResource(R.string.blocklist_import_done_action)
                },
            )
        }
    }
}

@Composable
private fun StackedActions(
    primaryLabel: String,
    onPrimary: () -> Unit,
    secondaryLabel: String,
    onSecondary: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(top = Spacing.Xl),
        verticalArrangement = Arrangement.spacedBy(Spacing.Sm),
        horizontalAlignment = Alignment.End,
    ) {
        Button(
            onClick = onPrimary,
            shapes = ButtonDefaults.shapes(),
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
        ) {
            Text(primaryLabel)
        }
        TextButton(
            onClick = onSecondary,
            shapes = ButtonDefaults.shapes(),
            modifier = Modifier.heightIn(min = 48.dp),
        ) {
            Text(secondaryLabel)
        }
    }
}

@Composable
private fun SummaryLine(plan: BlockListImport.Plan, modifier: Modifier = Modifier) {
    Text(
        stringResource(R.string.blocklist_import_preview, plan.add.size, plan.skipped, plan.invalid),
        style = MaterialTheme.typography.bodyLarge,
        modifier = modifier.testTag(BlockedTestTags.IMPORT_SUMMARY),
    )
}

@Composable
private fun ImportHint(plan: BlockListImport.Plan) {
    if (plan.add.isNotEmpty()) return
    val text = when {
        plan.skipped > 0 -> stringResource(R.string.blocklist_import_all_blocked)
        plan.invalid > 0 -> stringResource(R.string.blocklist_import_nothing_valid)
        else -> return
    }
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = Spacing.Xs),
    )
}
