package com.praveenpuglia.cleansms.ui.components

import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.ImageVector

/**
 * The app's icon button: always opts into the Material 3 Expressive shape-morph on press, so every
 * icon action in the chrome responds the same way. Use [AppIconButton] instead of a bare [IconButton].
 *
 * The 48dp minimum touch target is enforced here regardless of the screen's own sizing, and the
 * icon tint is resolved inside the button so disabled buttons dim with the button's own content colour.
 */
@Composable
fun AppIconButton(
    onClick: () -> Unit,
    icon: Painter,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    tint: Color = Color.Unspecified,
) {
    AppIconButton(onClick = onClick, modifier = modifier, enabled = enabled) {
        Icon(
            painter = icon,
            contentDescription = contentDescription,
            tint = if (tint.isSpecified) tint else LocalContentColor.current,
        )
    }
}

@Composable
fun AppIconButton(
    onClick: () -> Unit,
    icon: ImageVector,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    tint: Color = Color.Unspecified,
) {
    AppIconButton(onClick = onClick, modifier = modifier, enabled = enabled) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = if (tint.isSpecified) tint else LocalContentColor.current,
        )
    }
}

/** For icon buttons whose content is more than one icon (for example a BadgedBox around an icon). */
@Composable
fun AppIconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable () -> Unit,
) {
    IconButton(
        onClick = onClick,
        modifier = modifier.minimumInteractiveComponentSize(),
        enabled = enabled,
        shapes = IconButtonDefaults.shapes(),
        content = content,
    )
}
