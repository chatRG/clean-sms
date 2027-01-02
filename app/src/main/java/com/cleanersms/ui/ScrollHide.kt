package com.cleanersms.ui

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Pure direction/threshold decision for hiding a floating bar while a list scrolls down.
 *
 * Distances are pixels. A positive delta means the content moved toward its end (the finger moved
 * up, later items came into view); a negative delta means the content moved back toward its start.
 *
 * The bar only hides after [thresholdPx] of accumulated downward movement, so small jitters and
 * taps never toggle it. Any upward movement beyond [showSlopPx] brings it back at once.
 */
class ScrollHideTracker(
    private val thresholdPx: Float,
    private val showSlopPx: Float = 1f,
) {
    var hidden: Boolean = false
        private set

    private var downAccum = 0f

    /** Feed one vertical user-scroll delta. [canScroll] false (empty/short list) always shows. */
    fun onScroll(deltaPx: Float, canScroll: Boolean = true): Boolean {
        if (!canScroll) return show()
        when {
            deltaPx > 0f -> if (!hidden) {
                downAccum += deltaPx
                if (downAccum >= thresholdPx) {
                    hidden = true
                    downAccum = 0f
                }
            }
            deltaPx < 0f -> {
                downAccum = 0f
                if (hidden && -deltaPx >= showSlopPx) hidden = false
            }
        }
        return hidden
    }

    /** Force the bar visible and forget any partial downward travel. */
    fun show(): Boolean {
        hidden = false
        downAccum = 0f
        return hidden
    }
}

/**
 * Compose side of the scroll-hide rule: watches vertical user scrolls from every scrollable under
 * the main tab content through one nested-scroll connection, and exposes whether the floating bar
 * should currently be hidden. Horizontal swipes, overscroll, flings and programmatic jumps carry no
 * consumed vertical user scroll, so they leave the bar alone; [show] brings it back for tab
 * switches, search, selection, dialogs, the keyboard and list reloads.
 */
@Stable
class ScrollHideState internal constructor(
    thresholdPx: Float,
    showSlopPx: Float,
) {
    private val tracker = ScrollHideTracker(thresholdPx, showSlopPx)

    var hidden by mutableStateOf(false)
        private set

    fun show() {
        hidden = tracker.show()
    }

    internal fun onUserScroll(deltaPx: Float) {
        hidden = tracker.onScroll(deltaPx, canScroll = true)
    }

    val nestedScrollConnection: NestedScrollConnection = object : NestedScrollConnection {
        override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
            // Only user drags: a tab switch, date-strip jump or reload scrolls programmatically (SideEffect).
            if (source == NestedScrollSource.UserInput && consumed.y != 0f) {
                onUserScroll(-consumed.y)
            }
            return Offset.Zero
        }
    }
}

@Composable
fun rememberScrollHideState(
    threshold: Dp = 12.dp,
    showSlop: Dp = 1.dp,
): ScrollHideState {
    val density = LocalDensity.current
    return remember(density, threshold, showSlop) {
        ScrollHideState(
            thresholdPx = with(density) { threshold.toPx() },
            showSlopPx = with(density) { showSlop.toPx() },
        )
    }
}

/**
 * Reveals the hidden bar when the user taps the content (a tap that never turns into a drag). The
 * observer runs in the initial pointer pass without consuming anything, so scrolling, clicks and
 * long-press selection underneath behave exactly as before.
 */
fun Modifier.revealHiddenBarOnTap(state: ScrollHideState): Modifier = pointerInput(state) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        var dragged = false
        val slop = viewConfiguration.touchSlop
        while (true) {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            val change = event.changes.firstOrNull { it.id == down.id } ?: break
            if (!dragged && (change.position - down.position).getDistance() > slop) dragged = true
            if (!change.pressed) {
                if (!dragged) state.show()
                break
            }
        }
    }
}
