package com.praveenpuglia.cleansms.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.praveenpuglia.cleansms.R
import com.praveenpuglia.cleansms.ui.newmessage.SmsCounter
import com.praveenpuglia.cleansms.ui.theme.Spacing
import com.praveenpuglia.cleansms.ui.theme.tabular

/**
 * The bottom composer: a pill-shaped field one tonal step off the page, with Send beside it. No bar
 * and no shadow; the shape and the tonal step separate it from the conversation.
 *
 * - [lip]: shown in a small tab on the pill's top edge (the SMS counter); null hides it, sliding.
 *   The tab takes its own layout height while visible, so it never paints over the conversation.
 * - [simSlot]: when set, a SIM switch leads the pill, away from Send.
 * - [content]: the field itself (message text, or recipients).
 */
@Composable
fun ComposerBar(
    lip: (@Composable () -> Unit)?,
    simSlot: Int?,
    onSimToggle: () -> Unit,
    sendEnabled: Boolean,
    onSend: () -> Unit,
    sendTestTag: String,
    modifier: Modifier = Modifier,
    content: @Composable RowScope.() -> Unit,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = Spacing.Sm, end = Spacing.Sm, top = Spacing.Xs, bottom = Spacing.Sm),
        verticalAlignment = Alignment.Bottom,
    ) {
        // Starts at the same tonal step on both screens; the counter tab is only ever drawn while typing
        PillField(lip, Modifier.weight(1f)) {
            if (simSlot != null) {
                SimSwitch(
                    slot = simSlot,
                    onClick = onSimToggle,
                    description = stringResource(R.string.new_message_sim, simSlot),
                )
            }
            Row(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = FIELD_MIN_HEIGHT)
                    .padding(start = if (simSlot != null) 0.dp else Spacing.Lg, end = Spacing.Lg),
                verticalAlignment = Alignment.CenterVertically,
                content = content,
            )
        }
        // The send arrow springs up when there's something to send, and the button squares off when pressed
        val ready by animateFloatAsState(if (sendEnabled) 1f else 0f, MaterialTheme.motionScheme.fastSpatialSpec(), label = "sendReady")
        FilledIconButton(
            onClick = onSend,
            enabled = sendEnabled,
            shapes = IconButtonDefaults.shapes(),
            colors = IconButtonDefaults.filledIconButtonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                // A quiet neutral disc when there's nothing to send, instead of a just-faded primary one
                disabledContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
            ),
            modifier = Modifier
                .padding(start = Spacing.Sm)
                .size(FIELD_MIN_HEIGHT)
                .testTag(sendTestTag),
        ) {
            Icon(
                painterResource(R.drawable.ic_send),
                contentDescription = stringResource(R.string.new_message_send),
                modifier = Modifier.graphicsLayer {
                    val scale = 0.85f + 0.15f * ready
                    scaleX = scale
                    scaleY = scale
                    rotationZ = (1f - ready) * -30f
                },
            )
        }
    }
}

@Composable
private fun PillField(lip: (@Composable () -> Unit)?, modifier: Modifier, content: @Composable RowScope.() -> Unit) {
    val color = MaterialTheme.colorScheme.surfaceContainerHigh
    val layoutDirection = LocalLayoutDirection.current
    var lipSize by remember { mutableStateOf(IntSize.Zero) }
    // Keep drawing the last lip while it animates out
    var shownLip by remember { mutableStateOf(lip) }
    if (lip != null) shownLip = lip
    val lipState = remember { MutableTransitionState(false) }
    lipState.targetState = lip != null
    // Once the exit has finished the tab is gone from layout: stop drawing it too, so it can't ghost
    val drawnLip = if (lip != null || !lipState.isIdle) lipSize else IntSize.Zero
    Box(modifier.drawBehind { drawPath(pillWithLip(size, drawnLip, layoutDirection), color) }) {
        Column(Modifier.fillMaxWidth()) {
            // The lip takes real layout space above the pill while visible, so the conversation is
            // never painted over; it shrinks back to zero as it hides.
            AnimatedVisibility(
                visibleState = lipState,
                enter = expandVertically(
                    animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec(),
                    expandFrom = Alignment.Bottom,
                ) + fadeIn(MaterialTheme.motionScheme.defaultEffectsSpec()),
                exit = shrinkVertically(
                    animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec(),
                    shrinkTowards = Alignment.Bottom,
                ) + fadeOut(MaterialTheme.motionScheme.defaultEffectsSpec()),
                modifier = Modifier
                    .align(Alignment.End)
                    .padding(end = LIP_END_INSET)
                    .onSizeChanged { lipSize = it },
            ) {
                Box(Modifier.height(LIP_HEIGHT).padding(horizontal = Spacing.Md), contentAlignment = Alignment.Center) {
                    shownLip?.invoke()
                }
            }
            CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom, content = content)
            }
        }
    }
}

/**
 * The count and "2 SMS" in fixed-width digits, end-aligned in a fixed minimum width, so the digits
 * change in place as you type and the lip doesn't resize with every keystroke.
 */
@Composable
fun SmsCounterLabel(counter: SmsCounter, counterTag: String, partsTag: String) {
    val style = MaterialTheme.typography.labelMedium.tabular()
    val color = if (counter.nearLimit) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        modifier = Modifier
            .heightIn(min = LIP_HEIGHT)
            .widthIn(min = 64.dp),
        horizontalArrangement = Arrangement.spacedBy(Spacing.Sm, Alignment.End),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            counter.counterText,
            style = style,
            color = color,
            modifier = Modifier.testTag(counterTag),
        )
        counter.partsText?.let {
            Text(it, style = style, color = color, modifier = Modifier.testTag(partsTag))
        }
    }
}

private val FIELD_MIN_HEIGHT = 48.dp
private val FIELD_CORNER = 24.dp
private val LIP_HEIGHT = 28.dp
private val LIP_CORNER = 12.dp
private val LIP_FILLET = 8.dp
// The lip sits on the straight part of the pill's top edge: clear of the end corner and its fillet
private val LIP_END_INSET = FIELD_CORNER + LIP_FILLET

/**
 * A rounded rectangle (a pill while it's one line tall) filling the bottom of [size], with a tab of
 * [lip]'s size rising above its top edge ([lip]'s height is the space reserved above the pill),
 * [LIP_END_INSET] from the end, flaring into the field with concave fillets.
 */
private fun DrawScope.pillWithLip(size: Size, lip: IntSize, layoutDirection: LayoutDirection): Path {
    val lipHeight = if (lip.width > 0 && lip.height > 0) lip.height.toFloat() else 0f
    val pillTop = lipHeight
    val pillHeight = (size.height - lipHeight).coerceAtLeast(0f)
    val radius = FIELD_CORNER.toPx().coerceAtMost(pillHeight / 2f)
    val path = Path().apply {
        moveTo(radius, pillTop)
        if (lipHeight > 0f) {
            val top = 0f
            val end = size.width - LIP_END_INSET.toPx()
            val start = end - lip.width
            val r = LIP_CORNER.toPx().coerceAtMost(lipHeight / 2f)
            val f = LIP_FILLET.toPx().coerceAtMost(lipHeight / 2f)
            lineTo(start - f, pillTop)
            arcTo(Rect(start - 2 * f, pillTop - 2 * f, start, pillTop), 90f, -90f, false)
            lineTo(start, top + r)
            arcTo(Rect(start, top, start + 2 * r, top + 2 * r), 180f, 90f, false)
            lineTo(end - r, top)
            arcTo(Rect(end - 2 * r, top, end, top + 2 * r), 270f, 90f, false)
            lineTo(end, pillTop - f)
            arcTo(Rect(end, pillTop - 2 * f, end + 2 * f, pillTop), 180f, -90f, false)
        }
        lineTo(size.width - radius, pillTop)
        arcTo(Rect(size.width - 2 * radius, pillTop, size.width, pillTop + 2 * radius), 270f, 90f, false)
        lineTo(size.width, size.height - radius)
        arcTo(Rect(size.width - 2 * radius, size.height - 2 * radius, size.width, size.height), 0f, 90f, false)
        lineTo(radius, size.height)
        arcTo(Rect(0f, size.height - 2 * radius, 2 * radius, size.height), 90f, 90f, false)
        lineTo(0f, pillTop + radius)
        arcTo(Rect(0f, pillTop, 2 * radius, pillTop + 2 * radius), 180f, 90f, false)
        close()
    }
    // Laid out at the end edge; mirror for right-to-left
    if (layoutDirection == LayoutDirection.Rtl) {
        path.transform(Matrix().apply { scale(-1f, 1f); translate(-size.width, 0f) })
    }
    return path
}
