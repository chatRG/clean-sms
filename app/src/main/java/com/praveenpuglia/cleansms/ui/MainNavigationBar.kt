package com.praveenpuglia.cleansms.ui

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.ShortNavigationBar
import androidx.compose.material3.ShortNavigationBarArrangement
import androidx.compose.material3.ShortNavigationBarItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.praveenpuglia.cleansms.R

enum class MainTab { MESSAGES, HIGHLIGHTS, STATS }

@Composable
fun MainNavigationBar(
    selected: MainTab,
    onSelect: (MainTab) -> Unit,
    highlightsEnabled: Boolean = true,
    modifier: Modifier = Modifier,
) {
    // A floating pill: centered destinations, no full-width bar, and a lifted container with a shadow.
    ShortNavigationBar(
        modifier = modifier.shadow(elevation = 8.dp, shape = CircleShape, clip = false),
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        windowInsets = WindowInsets(0),
        arrangement = ShortNavigationBarArrangement.Centered,
    ) {
        ShortNavigationBarItem(
            selected = selected == MainTab.MESSAGES,
            onClick = { onSelect(MainTab.MESSAGES) },
            icon = { MessagesIcon(selected) },
            label = { Text(stringResource(R.string.nav_messages)) },
        )
        if (highlightsEnabled) {
            ShortNavigationBarItem(
                selected = selected == MainTab.HIGHLIGHTS,
                onClick = { onSelect(MainTab.HIGHLIGHTS) },
                icon = { HighlightsIcon(selected) },
                label = { Text(stringResource(R.string.nav_highlights)) },
            )
        }
        ShortNavigationBarItem(
            selected = selected == MainTab.STATS,
            onClick = { onSelect(MainTab.STATS) },
            icon = { StatsIcon() },
            label = { Text(stringResource(R.string.nav_stats)) },
        )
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
