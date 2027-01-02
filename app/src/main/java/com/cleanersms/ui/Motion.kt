package com.cleanersms.ui

import android.provider.Settings
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.TweenSpec
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext

/**
 * Shared motion specs for the app's own transitions. They keep Material 3 Expressive's short
 * springy character while settling well under ~200ms, and never bounce a control that gets tapped
 * repeatedly. The theme's expressive motion scheme is tuned for large, showcase transitions; these
 * are tuned for repeated feedback on everyday screens.
 */

/**
 * Small transforms, slide-ins and layout settling: a tight spring that settles in roughly 120ms
 * with barely a hint of overshoot (~0.5%).
 */
fun <T> snappySpatialSpec(): SpringSpec<T> = spring(dampingRatio = 0.85f, stiffness = 1600f)

/**
 * A small "stamp" pop for checks and completion badges: settles in roughly 130ms with about 4%
 * overshoot, enough to feel expressive without reading as a wobble.
 */
fun <T> stampSpatialSpec(): SpringSpec<T> = spring(dampingRatio = 0.72f, stiffness = 1800f)

/**
 * Press, selection and tonal colour feedback: critically damped, so it responds within a few
 * frames and never overshoots a colour or a frequently tapped control.
 */
fun <T> quickEffectsSpec(): SpringSpec<T> = spring(dampingRatio = 1f, stiffness = 3800f)

/** Short fades, slides, scroll glides and one-shot progress: ~140ms eased, no bounce. */
fun <T> snappyEffectsSpec(): TweenSpec<T> = tween(durationMillis = 140, easing = FastOutSlowInEasing)

/**
 * The nav pill's shared selection indicator sliding between items: a tight spring with a hint of
 * settle (~160ms), so the capsule lands on the new item without looking like a bounce.
 */
fun <T> pillSpatialSpec(): SpringSpec<T> = spring(dampingRatio = 0.82f, stiffness = 1200f)

/**
 * Larger moves that should stay calm and readable: page/tab switches and the floating bar sliding
 * out for a scroll. ~200ms eased, no bounce and no overshoot.
 */
fun <T> pageEffectsSpec(): TweenSpec<T> = tween(durationMillis = 200, easing = FastOutSlowInEasing)

/** True when the user has turned system animations off (developer options / accessibility). */
@Composable
fun rememberReducedMotion(): Boolean {
    val context = LocalContext.current
    return remember(context) {
        runCatching {
            Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
        }.getOrDefault(false)
    }
}
