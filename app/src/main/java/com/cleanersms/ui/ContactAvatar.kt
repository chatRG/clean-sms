package com.cleanersms.ui

import androidx.core.net.toUri
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import com.cleanersms.ScaledBitmaps
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.material3.Text
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Smallest avatar that draws an initial; below this the circle is too small for a legible glyph. */
private val InitialMinSize = 28.dp

@Composable
fun ContactAvatar(
    label: String,
    photoUri: String?,
    size: Dp,
    background: Color,
    foreground: Color,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val sizePx = with(LocalDensity.current) { size.roundToPx() }
    // A hit in the bitmap cache draws on the very first frame; otherwise decode once off the main thread.
    val cached = remember(photoUri, sizePx) {
        photoUri?.let { photo -> runCatching { ScaledBitmaps.peek(photo.toUri(), sizePx) }.getOrNull() }
    }
    val decoded by produceState<ImageBitmap?>(cached?.asImageBitmap(), photoUri, sizePx) {
        if (cached != null) {
            value = cached.asImageBitmap()
            return@produceState
        }
        value = null
        if (photoUri != null) {
            value = withContext(Dispatchers.IO) {
                runCatching { ScaledBitmaps.decode(context, photoUri.toUri(), sizePx) }.getOrNull()
            }?.asImageBitmap()
        }
    }
    val bitmap = if (photoUri == null) null else cached?.asImageBitmap() ?: decoded
    Box(
        // Clipped before the caller's modifier so a click ripple stays circular, and again after it so content
        // the caller scales (the inbox's selection animation) stays a circle too
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .then(modifier)
            .clip(CircleShape)
            .background(background),
        contentAlignment = Alignment.Center,
    ) {
        if (bitmap != null) {
            Image(
                painter = BitmapPainter(bitmap!!),
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
            )
        } else if (size >= InitialMinSize) {
            val style = if (size >= 40.dp) {
                MaterialTheme.typography.titleMediumEmphasized
            } else {
                MaterialTheme.typography.labelLarge
            }
            Text(
                label.firstOrNull { it.isLetter() }?.uppercaseChar()?.toString() ?: "#",
                color = foreground,
                style = style,
                maxLines = 1,
            )
        }
    }
}
