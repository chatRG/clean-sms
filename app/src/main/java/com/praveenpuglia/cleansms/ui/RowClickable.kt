package com.praveenpuglia.cleansms.ui

import androidx.compose.foundation.combinedClickable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role

/**
 * One clickable row target with the semantics the app's custom rows were missing: an explicit
 * button role and, where the result is not obvious, an action label for TalkBack. Pass
 * [onLongClick] only when the row also supports selection.
 */
fun Modifier.rowClickable(
    onClick: () -> Unit,
    onClickLabel: String? = null,
    onLongClick: (() -> Unit)? = null,
    enabled: Boolean = true,
    role: Role? = Role.Button,
): Modifier = combinedClickable(
    enabled = enabled,
    onClickLabel = onClickLabel,
    role = role,
    onLongClickLabel = null,
    onLongClick = onLongClick,
    onDoubleClick = null,
    onClick = onClick,
)
