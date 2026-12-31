package com.praveenpuglia.cleansms

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.drawable.GradientDrawable
import android.widget.TextView
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import com.google.android.material.color.MaterialColors

object AvatarColorResolver {
    private data class PaletteEntry(
        val backgroundAttr: Int,
        val backgroundFallbackRes: Int,
        val foregroundAttr: Int,
        val foregroundFallbackRes: Int
    )

    private val palette = listOf(
        PaletteEntry(
            com.google.android.material.R.attr.colorPrimaryContainer,
            R.color.avatar_fallback_bg_primary,
            com.google.android.material.R.attr.colorOnPrimaryContainer,
            R.color.avatar_fallback_fg_primary
        ),
        PaletteEntry(
            com.google.android.material.R.attr.colorSecondaryContainer,
            R.color.avatar_fallback_bg_secondary,
            com.google.android.material.R.attr.colorOnSecondaryContainer,
            R.color.avatar_fallback_fg_secondary
        ),
        PaletteEntry(
            com.google.android.material.R.attr.colorTertiaryContainer,
            R.color.avatar_fallback_bg_tertiary,
            com.google.android.material.R.attr.colorOnTertiaryContainer,
            R.color.avatar_fallback_fg_tertiary
        ),
        PaletteEntry(
            com.google.android.material.R.attr.colorSurfaceVariant,
            R.color.avatar_fallback_bg_surface_variant,
            com.google.android.material.R.attr.colorOnSurfaceVariant,
            R.color.avatar_fallback_fg_surface_variant
        )
    )

    fun applyTo(textView: TextView, key: String) {
        val (background, foreground) = resolve(textView.context, key.ifBlank { "?" })
        val backgroundDrawable = textView.background
        if (backgroundDrawable is GradientDrawable) {
            backgroundDrawable.mutate()
            backgroundDrawable.setColor(background)
        } else {
            ViewCompat.setBackgroundTintList(textView, ColorStateList.valueOf(background))
        }
        textView.setTextColor(foreground)
    }

    fun resolve(context: Context, key: String): Pair<Int, Int> {
        if (palette.isEmpty()) {
            val defaultBg = ContextCompat.getColor(context, R.color.avatar_fallback_bg_primary)
            val defaultFg = ContextCompat.getColor(context, R.color.avatar_fallback_fg_primary)
            return defaultBg to defaultFg
        }
        val resolved = palette.map { entry ->
            val background = MaterialColors.getColor(
                context,
                entry.backgroundAttr,
                ContextCompat.getColor(context, entry.backgroundFallbackRes)
            )
            val foreground = MaterialColors.getColor(
                context,
                entry.foregroundAttr,
                ContextCompat.getColor(context, entry.foregroundFallbackRes)
            )
            background to foreground
        }
        return resolved[indexFor(key.ifBlank { "?" }, resolved.size)]
    }

    /** Compose palette, so avatars follow the dynamic scheme instead of the XML baseline. */
    fun resolve(scheme: ColorScheme, key: String): Pair<Color, Color> {
        val entries = listOf(
            scheme.primaryContainer to scheme.onPrimaryContainer,
            scheme.secondaryContainer to scheme.onSecondaryContainer,
            scheme.tertiaryContainer to scheme.onTertiaryContainer,
            scheme.surfaceVariant to scheme.onSurfaceVariant,
        )
        return entries[indexFor(key.ifBlank { "?" }, entries.size)]
    }

    /** Spreads neighbouring keys apart; `ushr 1` keeps the product non-negative. */
    private fun indexFor(key: String, size: Int): Int =
        ((key.hashCode() * HashMultiplier) ushr 1) % size

    /** Golden-ratio constant 0x9E3779B1 as a signed 32-bit Int; odd, so it never collapses keys. */
    private const val HashMultiplier = -0x61C8864F
}

@Composable
fun rememberAvatarColors(label: String): Pair<Color, Color> {
    val scheme = MaterialTheme.colorScheme
    return remember(scheme, label) { AvatarColorResolver.resolve(scheme, label) }
}
