package com.praveenpuglia.cleansms.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import com.google.android.material.color.MaterialColors

/**
 * Semantic money colours. [debit] is routine money out and stays neutral ink, so the scheme's error
 * colour keeps meaning "something went wrong"; [credit] is a green harmonised toward the dynamic
 * palette (Material has no green role), light or dark to match the surface.
 */
@Immutable
data class MoneyColors(val debit: Color, val credit: Color)

val LocalMoneyColors = staticCompositionLocalOf { MoneyColors(Color.Unspecified, Color.Unspecified) }

@Composable
fun moneyColors(): MoneyColors = LocalMoneyColors.current

internal fun moneyColorsFor(scheme: ColorScheme): MoneyColors {
    val dark = scheme.surface.luminance() < 0.5f
    return MoneyColors(
        debit = scheme.onSurface,
        credit = Color(MaterialColors.harmonize(if (dark) CREDIT_GREEN_DARK else CREDIT_GREEN_LIGHT, scheme.primary.toArgb())),
    )
}

private const val CREDIT_GREEN_LIGHT = 0xFF146C2E.toInt()
private const val CREDIT_GREEN_DARK = 0xFF7DDA8F.toInt()
