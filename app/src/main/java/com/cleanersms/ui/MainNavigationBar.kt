package com.cleanersms.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.cleanersms.R

enum class MainTab { MESSAGES, REMINDERS }

/**
 * M3 Expressive floating navigation pill: a compact, content-hugging capsule with a soft shadow.
 * Every destination stacks its icon over its label, the selected one sits in a tonal capsule that
 * wraps both, and Search / Settings live here instead of a top app bar.
 */
@Composable
fun MainNavigationBar(
    selected: MainTab,
    onSelect: (MainTab) -> Unit,
    searchSelected: Boolean = false,
    onSearch: () -> Unit = {},
    onSettings: () -> Unit = {},
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    Surface(
        modifier = modifier,
        shape = CircleShape,
        color = glassSurfaceColor(),
        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        border = BorderStroke(1.dp, glassBorderColor()),
        tonalElevation = 0.dp,
        shadowElevation = 6.dp,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(0.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            NavPillItem(
                selected = !searchSelected && selected == MainTab.MESSAGES,
                onClick = { onSelect(MainTab.MESSAGES) },
                label = stringResource(R.string.nav_messages),
                iconRes = if (selected == MainTab.MESSAGES) R.drawable.ic_chat_filled else R.drawable.ic_chat,
                enabled = enabled,
            )
            NavPillItem(
                selected = !searchSelected && selected == MainTab.REMINDERS,
                onClick = { onSelect(MainTab.REMINDERS) },
                label = stringResource(R.string.nav_reminders),
                iconRes = R.drawable.ic_notifications,
                enabled = enabled,
            )
            NavPillItem(
                selected = searchSelected,
                onClick = onSearch,
                label = stringResource(R.string.nav_search),
                iconRes = R.drawable.ic_search,
                enabled = enabled,
            )
            NavPillItem(
                selected = false,
                onClick = onSettings,
                label = stringResource(R.string.settings_title),
                iconRes = R.drawable.ic_settings,
                enabled = enabled,
            )
        }
    }
}

@Composable
private fun NavPillItem(
    selected: Boolean,
    onClick: () -> Unit,
    label: String,
    iconRes: Int,
    enabled: Boolean = true,
) {
    val container by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent,
        animationSpec = MaterialTheme.motionScheme.defaultEffectsSpec(),
        label = "navItemContainer",
    )
    val content by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        animationSpec = MaterialTheme.motionScheme.defaultEffectsSpec(),
        label = "navItemContent",
    )
    CompositionLocalProvider(LocalContentColor provides content) {
        Column(
            modifier = Modifier
                .clip(CircleShape)
                .background(container)
                .selectable(
                    selected = selected,
                    enabled = enabled,
                    interactionSource = remember { MutableInteractionSource() },
                    indication = ripple(bounded = false),
                    role = Role.Tab,
                    onClick = onClick,
                )
                .padding(horizontal = 7.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(
                painterResource(iconRes),
                contentDescription = null,
                modifier = Modifier.height(22.dp),
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                maxLines = 1,
            )
        }
    }
}

/** The compose action, floating beside the navigation pill as its own circular button. */
@Composable
fun ComposeFab(onClick: () -> Unit, modifier: Modifier = Modifier) {
    FloatingActionButton(
        onClick = onClick,
        modifier = modifier.size(56.dp),
        shape = CircleShape,
        containerColor = MaterialTheme.colorScheme.primary,
        contentColor = MaterialTheme.colorScheme.onPrimary,
        elevation = FloatingActionButtonDefaults.elevation(
            defaultElevation = 6.dp,
            pressedElevation = 8.dp,
            focusedElevation = 6.dp,
            hoveredElevation = 8.dp,
        ),
    ) {
        Icon(
            painterResource(R.drawable.ic_add),
            contentDescription = stringResource(R.string.main_new_message),
        )
    }
}

@Composable
fun MainNavigationRail(
    selected: MainTab,
    onSelect: (MainTab) -> Unit,
    searchSelected: Boolean = false,
    onSearch: () -> Unit = {},
    onSettings: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    NavigationRail(modifier = modifier) {
        NavigationRailItem(
            selected = !searchSelected && selected == MainTab.MESSAGES,
            onClick = { onSelect(MainTab.MESSAGES) },
            icon = { MessagesIcon(selected) },
            label = { Text(stringResource(R.string.nav_messages)) },
        )
        NavigationRailItem(
            selected = !searchSelected && selected == MainTab.REMINDERS,
            onClick = { onSelect(MainTab.REMINDERS) },
            icon = { Icon(painterResource(R.drawable.ic_notifications), contentDescription = null) },
            label = { Text(stringResource(R.string.nav_reminders)) },
        )
        NavigationRailItem(
            selected = searchSelected,
            onClick = onSearch,
            icon = { Icon(painterResource(R.drawable.ic_search), contentDescription = null) },
            label = { Text(stringResource(R.string.nav_search)) },
        )
        NavigationRailItem(
            selected = false,
            onClick = onSettings,
            icon = { Icon(painterResource(R.drawable.ic_settings), contentDescription = null) },
            label = { Text(stringResource(R.string.settings_title)) },
        )
    }
}

@Composable
private fun MessagesIcon(selected: MainTab) {
    Icon(
        painterResource(if (selected == MainTab.MESSAGES) R.drawable.ic_chat_filled else R.drawable.ic_chat),
        contentDescription = null,
    )
}



/** Translucent "glass" fill shared by the floating bottom controls. */
@Composable
fun glassSurfaceColor(): Color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.78f)

/** Thin light-catching rim that sells the glass edge without a hard outline. */
@Composable
fun glassBorderColor(): Color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
