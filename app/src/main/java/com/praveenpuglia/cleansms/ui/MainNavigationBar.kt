package com.praveenpuglia.cleansms.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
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
import com.praveenpuglia.cleansms.R

enum class MainTab { MESSAGES, HIGHLIGHTS, STATS }

/**
 * M3 Expressive floating navigation pill: a compact, content-hugging capsule with a soft shadow.
 * Each destination stacks its icon over its label, and the selected one sits in a tonal capsule
 * that wraps both.
 */
@Composable
fun MainNavigationBar(
    selected: MainTab,
    onSelect: (MainTab) -> Unit,
    highlightsEnabled: Boolean = true,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainer,
        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        tonalElevation = 0.dp,
        shadowElevation = 6.dp,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            NavPillItem(
                selected = selected == MainTab.MESSAGES,
                onClick = { onSelect(MainTab.MESSAGES) },
                label = stringResource(R.string.nav_messages),
                iconRes = if (selected == MainTab.MESSAGES) R.drawable.ic_chat_filled else R.drawable.ic_chat,
            )
            if (highlightsEnabled) {
                NavPillItem(
                    selected = selected == MainTab.HIGHLIGHTS,
                    onClick = { onSelect(MainTab.HIGHLIGHTS) },
                    label = stringResource(R.string.nav_highlights),
                    iconRes = if (selected == MainTab.HIGHLIGHTS) R.drawable.ic_lightbulb_filled else R.drawable.ic_lightbulb,
                )
            }
            NavPillItem(
                selected = selected == MainTab.STATS,
                onClick = { onSelect(MainTab.STATS) },
                label = stringResource(R.string.nav_stats),
                iconRes = R.drawable.ic_bar_chart,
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
) {
    val container by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent,
        animationSpec = MaterialTheme.motionScheme.defaultEffectsSpec(),
        label = "navItemContainer",
    )
    val content by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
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
                    interactionSource = remember { MutableInteractionSource() },
                    indication = ripple(bounded = false),
                    role = Role.Tab,
                    onClick = onClick,
                )
                .padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(
                painterResource(iconRes),
                contentDescription = null,
                modifier = Modifier.height(24.dp),
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                maxLines = 1,
            )
        }
    }
}

@Composable
fun MainNavigationRail(
    selected: MainTab,
    onSelect: (MainTab) -> Unit,
    highlightsEnabled: Boolean = true,
    modifier: Modifier = Modifier,
) {
    NavigationRail(modifier = modifier) {
        NavigationRailItem(
            selected = selected == MainTab.MESSAGES,
            onClick = { onSelect(MainTab.MESSAGES) },
            icon = { MessagesIcon(selected) },
            label = { Text(stringResource(R.string.nav_messages)) },
        )
        if (highlightsEnabled) {
            NavigationRailItem(
                selected = selected == MainTab.HIGHLIGHTS,
                onClick = { onSelect(MainTab.HIGHLIGHTS) },
                icon = { HighlightsIcon(selected) },
                label = { Text(stringResource(R.string.nav_highlights)) },
            )
        }
        NavigationRailItem(
            selected = selected == MainTab.STATS,
            onClick = { onSelect(MainTab.STATS) },
            icon = { StatsIcon() },
            label = { Text(stringResource(R.string.nav_stats)) },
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

@Composable
private fun HighlightsIcon(selected: MainTab) {
    Icon(
        painterResource(if (selected == MainTab.HIGHLIGHTS) R.drawable.ic_lightbulb_filled else R.drawable.ic_lightbulb),
        contentDescription = null,
    )
}

@Composable
private fun StatsIcon() {
    Icon(
        painterResource(R.drawable.ic_bar_chart),
        contentDescription = null,
    )
}
