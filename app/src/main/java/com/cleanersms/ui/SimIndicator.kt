package com.cleanersms.ui

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.snap
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.cleanersms.R
import com.cleanersms.SimSlots
import com.cleanersms.ui.components.AppIconButton

/** The inline SIM badge next to timestamps: large enough for its 11sp digit. */
val SimIndicatorSize = 18.dp

/** Space between the badge's edge and its card outline (Material Symbols sim_card spans x=160..800 of 960). */
val SimIndicatorEndInset = SimIndicatorSize * (160f / 960f)

/** Shows SIM badges only when the phone has more than one active SIM. */
@Composable
fun rememberShowSimBadge(): Boolean {
    val context = LocalContext.current
    return remember(context) { SimSlots.activeSims(context).size > 1 }
}

@Composable
fun SimIndicator(
    slot: Int?,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    description: String? = null,
) {
    val resolvedDescription = description ?: stringResource(R.string.sim_badge, slot ?: 0)
    SimGlyph(
        slot = slot,
        color = color,
        width = SimIndicatorSize,
        height = SimIndicatorSize,
        style = MaterialTheme.typography.labelSmall,
        topPadding = 1.dp,
        modifier = modifier.clearAndSetSemantics { contentDescription = resolvedDescription },
    )
}

/**
 * The SIM to send from, as the composer field's leading icon (a 48dp icon button, like a text field's
 * leading icon); tap to switch.
 */
@Composable
fun SimSwitch(
    slot: Int,
    onClick: () -> Unit,
    description: String,
    modifier: Modifier = Modifier,
) {
    val reducedMotion = rememberReducedMotion()
    AppIconButton(
        onClick = onClick,
        modifier = modifier.semantics { contentDescription = description },
    ) {
        Crossfade(
            targetState = slot,
            animationSpec = if (reducedMotion) snap<Float>() else quickEffectsSpec(),
            label = "sim_slot_switch",
        ) { currentSlot ->
            SimGlyph(
                slot = currentSlot,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                width = 24.dp,
                height = 24.dp,
                style = MaterialTheme.typography.labelSmall,
                topPadding = 2.dp,
            )
        }
    }
}

@Composable
private fun SimGlyph(
    slot: Int?,
    color: Color,
    width: Dp,
    height: Dp,
    style: TextStyle,
    topPadding: Dp,
    modifier: Modifier = Modifier,
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(width = width, height = height),
    ) {
        Icon(
            painterResource(R.drawable.ic_sim_outline),
            contentDescription = null,
            tint = color,
            modifier = Modifier.fillMaxSize(),
        )
        Text(
            (slot ?: "?").toString(),
            color = color,
            style = style,
            maxLines = 1,
            modifier = Modifier.padding(top = topPadding),
        )
    }
}
