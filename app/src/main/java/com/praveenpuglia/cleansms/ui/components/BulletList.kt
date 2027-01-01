package com.praveenpuglia.cleansms.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.TextStyle
import com.praveenpuglia.cleansms.ui.theme.Spacing

/**
 * A bulleted list where the bullet is decorative: TalkBack reads the point, not "bullet", and every
 * list in the app shares the same gap and alignment. Bullets are muted to onSurfaceVariant and sit
 * on the first text baseline, so wrapped points stay aligned at any font scale.
 */
@Composable
fun BulletList(
    points: List<String>,
    modifier: Modifier = Modifier,
    style: TextStyle = LocalTextStyle.current,
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(Spacing.Sm)) {
        points.forEach { point ->
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.Sm)) {
                Text(
                    text = "•",
                    style = style,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.clearAndSetSemantics { }.alignByBaseline(),
                )
                Text(point, style = style, modifier = Modifier.alignByBaseline())
            }
        }
    }
}
