package com.praveenpuglia.cleansms.ui.adaptive

import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Material 3 window width classes, by the width available to the app. */
enum class WindowWidth { COMPACT, MEDIUM, EXPANDED }

/** 600dp and 840dp are the Material 3 window size-class breakpoints. */
@Composable
fun rememberWindowWidth(): WindowWidth {
    val widthDp = LocalConfiguration.current.screenWidthDp
    return when {
        widthDp < 600 -> WindowWidth.COMPACT
        widthDp < 840 -> WindowWidth.MEDIUM
        else -> WindowWidth.EXPANDED
    }
}

/** Caps a reading column on tablets and foldables so lines never run the full width of the window. */
fun Modifier.readableWidth(max: Dp = 640.dp): Modifier = widthIn(max = max)
