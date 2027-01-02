package com.cleanersms.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.boundsInParent
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.cleanersms.R
import kotlin.math.roundToInt

enum class MainTab { MESSAGES, REMINDERS }

/**
 * M3 Expressive floating navigation pill: a compact, content-hugging capsule with a soft shadow.
 * Every destination stacks its icon over its label and has a fixed size per label (whichever weight
 * it is drawn in), while one shared capsule slides between the selected items. Search / Settings
 * live here instead of a top app bar.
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
    val reducedMotion = rememberReducedMotion()
    val bounds = remember { mutableStateMapOf<Int, Rect>() }
    val selectedIndex = when {
        searchSelected -> 2
        selected == MainTab.MESSAGES -> 0
        else -> 1
    }
    Surface(
        modifier = modifier,
        shape = CircleShape,
        color = glassSurfaceColor(),
        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        border = BorderStroke(1.dp, glassBorderColor()),
        tonalElevation = 0.dp,
        shadowElevation = 6.dp,
    ) {
        Box(Modifier.padding(horizontal = 4.dp, vertical = 4.dp)) {
            NavSelectionIndicator(
                selectedIndex = selectedIndex,
                bounds = bounds,
                reducedMotion = reducedMotion,
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(0.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                NavPillItem(
                    selected = !searchSelected && selected == MainTab.MESSAGES,
                    onClick = { onSelect(MainTab.MESSAGES) },
                    label = stringResource(R.string.nav_messages),
                    iconRes = if (selected == MainTab.MESSAGES) R.drawable.ic_chat_filled else R.drawable.ic_chat,
                    enabled = enabled,
                    onMeasured = { bounds[0] = it },
                )
                NavPillItem(
                    selected = !searchSelected && selected == MainTab.REMINDERS,
                    onClick = { onSelect(MainTab.REMINDERS) },
                    label = stringResource(R.string.nav_reminders),
                    iconRes = R.drawable.ic_notifications,
                    enabled = enabled,
                    onMeasured = { bounds[1] = it },
                )
                NavPillItem(
                    selected = searchSelected,
                    onClick = onSearch,
                    label = stringResource(R.string.nav_search),
                    iconRes = R.drawable.ic_search,
                    enabled = enabled,
                    onMeasured = { bounds[2] = it },
                )
                NavPillItem(
                    selected = false,
                    onClick = onSettings,
                    label = stringResource(R.string.settings_title),
                    iconRes = R.drawable.ic_settings,
                    enabled = enabled,
                    onMeasured = { bounds[3] = it },
                )
            }
        }
    }
}

/**
 * The single tonal capsule behind the selected destination. It is drawn (not laid out) from the
 * measured bounds of the items, so moving between destinations is a spring on translation and
 * width rather than a layout pass. Bounds arrive after the first layout; the first capsule snaps
 * into place instead of flying in from the origin.
 */
@Composable
private fun BoxScope.NavSelectionIndicator(
    selectedIndex: Int,
    bounds: Map<Int, Rect>,
    reducedMotion: Boolean,
) {
    val indicatorColor = MaterialTheme.colorScheme.secondaryContainer
    val progress = remember { Animatable(1f) }
    var from by remember { mutableStateOf(Rect.Zero) }
    var to by remember { mutableStateOf(Rect.Zero) }
    var settledIndex by remember { mutableIntStateOf(selectedIndex) }

    LaunchedEffect(selectedIndex, bounds[selectedIndex], reducedMotion) {
        val target = bounds[selectedIndex] ?: return@LaunchedEffect
        if (to == Rect.Zero) {
            from = target
            to = target
            settledIndex = selectedIndex
            progress.snapTo(1f)
            return@LaunchedEffect
        }
        if (target == to && selectedIndex == settledIndex) return@LaunchedEffect
        if (reducedMotion) {
            from = target
            to = target
            settledIndex = selectedIndex
            progress.snapTo(1f)
        } else {
            // Start from whatever is on screen right now, so a mid-flight retarget carries on smoothly.
            from = lerpRect(from, to, progress.value)
            to = target
            settledIndex = selectedIndex
            progress.snapTo(0f)
            progress.animateTo(1f, pillSpatialSpec())
        }
    }

    Box(
        Modifier
            .matchParentSize()
            .drawBehind {
                val target = bounds[selectedIndex] ?: return@drawBehind
                val rect = if (to == Rect.Zero) {
                    target
                } else {
                    lerpRect(from, to, progress.value.coerceIn(-0.05f, 1.05f))
                }
                val radius = rect.height / 2f
                drawRoundRect(
                    color = indicatorColor,
                    topLeft = Offset(rect.left, rect.top),
                    size = Size(rect.width, rect.height),
                    cornerRadius = CornerRadius(radius, radius),
                )
            },
    )
}

private fun lerpRect(a: Rect, b: Rect, t: Float): Rect = Rect(
    left = a.left + (b.left - a.left) * t,
    top = a.top + (b.top - a.top) * t,
    right = a.right + (b.right - a.right) * t,
    bottom = a.bottom + (b.bottom - a.bottom) * t,
)

@Composable
private fun NavPillItem(
    selected: Boolean,
    onClick: () -> Unit,
    label: String,
    iconRes: Int,
    enabled: Boolean = true,
    onMeasured: (Rect) -> Unit = {},
) {
    val reducedMotion = rememberReducedMotion()
    val content by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        animationSpec = if (reducedMotion) snap<Color>() else quickEffectsSpec(),
        label = "navItemContent",
    )
    val weight by animateFloatAsState(
        targetValue = if (selected) 600f else 500f,
        animationSpec = if (reducedMotion) snap<Float>() else quickEffectsSpec<Float>(),
        label = "navItemWeight",
    )
    CompositionLocalProvider(LocalContentColor provides content) {
        Column(
            modifier = Modifier
                .clip(CircleShape)
                .selectable(
                    selected = selected,
                    enabled = enabled,
                    interactionSource = remember { MutableInteractionSource() },
                    indication = ripple(bounded = false),
                    role = Role.Tab,
                    onClick = onClick,
                )
                .onGloballyPositioned { coordinates ->
                    val rect = coordinates.boundsInParent()
                    if (rect.width > 0f && rect.height > 0f) onMeasured(rect)
                }
                .padding(horizontal = 7.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(
                painterResource(iconRes),
                contentDescription = null,
                modifier = Modifier.height(22.dp),
            )
            Spacer(Modifier.height(2.dp))
            Box(contentAlignment = Alignment.Center) {
                // Reserve the bolder label's width so the item never changes size as the weight eases in.
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    modifier = Modifier.clearAndSetSemantics { }.alpha(0f),
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight(weight.roundToInt()),
                    maxLines = 1,
                )
            }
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
fun glassSurfaceColor(): Color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.68f)

/** Thin light-catching rim that sells the glass edge without a hard outline. */
@Composable
fun glassBorderColor(): Color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)
