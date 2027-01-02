package com.cleanersms.ui

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.cleanersms.R
import com.cleanersms.SenderRule
import com.cleanersms.ui.components.AppIconButton
import com.cleanersms.ui.theme.Spacing

object SenderMenuTestTags {
    const val MENU = "sender_menu"
    const val BLOCK_CONFIRM = "sender_block_confirm"
    const val DELETE = "sender_delete"
    const val DELETE_CONFIRM = "sender_delete_confirm"
    fun rule(rule: SenderRule) = "sender_rule_${rule.name}"
}

/** Small icons after a sender's name for what's set on it. Blocked needs none: it shows only on its own screen. */
@Composable
fun SenderRuleIcons(rules: Set<SenderRule>) {
    if (SenderRule.PINNED in rules) RuleIcon(R.drawable.ic_pin, R.string.sender_pinned)
    if (SenderRule.MUTED in rules) RuleIcon(R.drawable.ic_notifications_off, R.string.sender_muted)
}

@Composable
private fun RuleIcon(@DrawableRes icon: Int, @StringRes description: Int) = Icon(
    painterResource(icon),
    contentDescription = stringResource(description),
    tint = MaterialTheme.colorScheme.onSurfaceVariant,
    modifier = Modifier.padding(start = Spacing.Sm).size(16.dp),
)

/** The ⋮ button that pins, mutes or blocks senders, or undoes it for the ones in [active]. Blocking asks first.
 * When [onDelete] is set, the menu ends with a danger-colored delete action labeled [deleteLabel]. */
@Composable
fun SenderMenu(
    active: Set<SenderRule>,
    onChange: (SenderRule, Boolean) -> Unit,
    enabled: Boolean = true,
    onDelete: (() -> Unit)? = null,
    @StringRes deleteLabel: Int = R.string.sender_delete,
) {
    var expanded by remember { mutableStateOf(false) }
    var confirmBlock by remember { mutableStateOf(false) }
    Box {
        AppIconButton(
            onClick = { expanded = true },
            icon = painterResource(R.drawable.ic_more_vert),
            contentDescription = stringResource(R.string.main_more_options),
            enabled = enabled,
            modifier = Modifier.testTag(SenderMenuTestTags.MENU),
        )
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            SenderRule.entries.forEach { rule ->
                val on = rule in active
                val label = stringResource(
                    when (rule) {
                        SenderRule.PINNED -> if (on) R.string.sender_unpin else R.string.sender_pin
                        SenderRule.MUTED -> if (on) R.string.sender_unmute else R.string.sender_mute
                        SenderRule.BLOCKED -> if (on) R.string.sender_unblock else R.string.sender_block
                    },
                )
                SenderMenuItem(
                    label = label,
                    icon = when (rule) {
                        SenderRule.PINNED -> if (on) R.drawable.ic_unpin else R.drawable.ic_pin
                        SenderRule.MUTED -> if (on) R.drawable.ic_notifications else R.drawable.ic_notifications_off
                        SenderRule.BLOCKED -> R.drawable.ic_block
                    },
                    testTag = SenderMenuTestTags.rule(rule),
                    onClick = {
                        expanded = false
                        if (rule == SenderRule.BLOCKED && !on) confirmBlock = true else onChange(rule, !on)
                    },
                )
            }
            if (onDelete != null) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                SenderMenuItem(
                    label = stringResource(deleteLabel),
                    icon = R.drawable.ic_delete,
                    testTag = SenderMenuTestTags.DELETE,
                    danger = true,
                    onClick = {
                        expanded = false
                        onDelete()
                    },
                )
            }
        }
    }
    if (confirmBlock) {
        AlertDialog(
            onDismissRequest = { confirmBlock = false },
            title = { Text(stringResource(R.string.sender_block_title)) },
            text = { Text(stringResource(R.string.sender_block_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmBlock = false
                        onChange(SenderRule.BLOCKED, true)
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    shapes = ButtonDefaults.shapes(),
                    modifier = Modifier.testTag(SenderMenuTestTags.BLOCK_CONFIRM),
                ) { Text(stringResource(R.string.sender_block)) }
            },
            dismissButton = {
                TextButton(
                    onClick = { confirmBlock = false },
                    shapes = ButtonDefaults.shapes(),
                ) { Text(stringResource(R.string.dialog_delete_negative)) }
            },
        )
    }
}

/** One menu row: a 48dp target with its action named for screen readers. */
@Composable
private fun SenderMenuItem(
    label: String,
    @DrawableRes icon: Int,
    testTag: String,
    danger: Boolean = false,
    onClick: () -> Unit,
) {
    val tint = if (danger) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .rowClickable(onClick = onClick, onClickLabel = label)
            .padding(horizontal = Spacing.Md)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painterResource(icon),
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(24.dp),
        )
        Text(
            label,
            color = if (danger) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.padding(start = Spacing.Md),
        )
    }
}
