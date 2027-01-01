package com.praveenpuglia.cleansms.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.material3.FloatingToolbarDefaults
import androidx.compose.material3.HorizontalFloatingToolbar
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.praveenpuglia.cleansms.R
import com.praveenpuglia.cleansms.ui.components.AppIconButton
import com.praveenpuglia.cleansms.ui.theme.Spacing

/**
 * A header row's content: [title] and [actions], which selecting swaps for "3 selected" and a close button.
 * Entering or leaving selection fades through: the old title fades out as the new one fades in, growing
 * from 92% at its start edge. Within selection the count rolls like an odometer.
 */
@Composable
fun RowScope.SelectionHeader(
    selectionCount: Int,
    onExitSelection: () -> Unit,
    title: @Composable () -> Unit,
    actions: @Composable RowScope.() -> Unit,
) {
    val roll = snappySpatialSpec<IntOffset>()
    val grow = snappySpatialSpec<Float>()
    val fadeOutSpec = quickEffectsSpec<Float>()
    val fadeInSpec = snappyEffectsSpec<Float>()
    // A fixed 120ms size settle instead of the motion scheme's slower default spring
    val sizeTransform = SizeTransform(clip = false, sizeAnimationSpec = { _, _ -> snappySpatialSpec<IntSize>() })
    fun fadeThroughEnter(fromStart: Boolean) =
        fadeIn(fadeInSpec) + scaleIn(grow, initialScale = 0.92f, transformOrigin = TransformOrigin(if (fromStart) 0f else 1f, 0.5f))
    AnimatedContent(
        targetState = selectionCount,
        transitionSpec = {
            if (initialState > 0 && targetState > 0) {
                val up = targetState > initialState
                (slideInVertically(roll) { if (up) it else -it } + fadeIn(fadeOutSpec))
                    .togetherWith(slideOutVertically(roll) { if (up) -it else it } + fadeOut(fadeOutSpec))
            } else {
                fadeThroughEnter(fromStart = true).togetherWith(fadeOut(fadeOutSpec))
            }.using(sizeTransform)
        },
        contentAlignment = Alignment.CenterStart,
        modifier = Modifier.weight(1f),
        label = "headerTitle",
    ) { count ->
        if (count > 0) {
            Text(
                pluralStringResource(R.plurals.selection_count, count, count),
                style = MaterialTheme.typography.titleLargeEmphasized,
                modifier = Modifier.padding(start = Spacing.Sm),
            )
        } else {
            title()
        }
    }
    AnimatedContent(
        targetState = selectionCount > 0,
        transitionSpec = { fadeThroughEnter(fromStart = false).togetherWith(fadeOut(fadeOutSpec)).using(sizeTransform) },
        contentAlignment = Alignment.CenterEnd,
        label = "headerActions",
    ) { selecting ->
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (selecting) {
                AppIconButton(
                    onClick = onExitSelection,
                    icon = painterResource(R.drawable.ic_close),
                    contentDescription = stringResource(R.string.main_exit_selection),
                )
            } else {
                actions()
            }
        }
    }
}

/**
 * Selection actions float over the list, where the thumb already is, instead of crowding the header.
 * Select all comes first; [actions] follow it.
 */
@Composable
fun SelectionToolbar(
    visible: Boolean,
    allSelected: Boolean,
    onSelectAll: () -> Unit,
    modifier: Modifier = Modifier,
    actions: @Composable RowScope.() -> Unit,
) {
    AnimatedVisibility(
        visible = visible,
        enter = slideInVertically(snappySpatialSpec<IntOffset>()) { it * 2 } + fadeIn(snappyEffectsSpec<Float>()),
        exit = slideOutVertically(snappySpatialSpec<IntOffset>()) { it * 2 } + fadeOut(quickEffectsSpec<Float>()),
        modifier = modifier,
    ) {
        HorizontalFloatingToolbar(expanded = true, colors = FloatingToolbarDefaults.standardFloatingToolbarColors()) {
            // Once everything is selected the same button deselects: it fills in and swaps to the deselect icon
            IconToggleButton(checked = allSelected, onCheckedChange = { onSelectAll() }, shapes = IconButtonDefaults.toggleableShapes()) {
                Crossfade(allSelected, animationSpec = quickEffectsSpec<Float>(), label = "selectAll") { all ->
                    Icon(
                        painterResource(if (all) R.drawable.ic_deselect else R.drawable.ic_select_all),
                        contentDescription = stringResource(if (all) R.string.deselect_all_content_description else R.string.select_all_content_description),
                    )
                }
            }
            actions()
        }
    }
}

/** A selected row fills with a soft rounded container that fades in, instead of snapping to a flat colour. */
@Composable
fun SelectableRowSurface(
    selected: Boolean,
    modifier: Modifier = Modifier,
    shape: Shape = MaterialTheme.shapes.large,
    content: @Composable () -> Unit,
) {
    val color by animateColorAsState(
        if (selected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0f),
        quickEffectsSpec<Color>(),
        label = "rowSelection",
    )
    Surface(
        modifier = modifier.semantics { this.selected = selected },
        color = color,
        shape = shape,
        content = content,
    )
}

/** The selected check. Spins and springs in with [progress] (overshooting a little), so selecting feels like a stamp. */
@Composable
fun SelectionCheck(progress: Float, modifier: Modifier = Modifier, iconSize: Dp = 24.dp) {
    if (progress <= 0.01f) return
    SelectionCheckSurface({ progress }, modifier, iconSize)
}

/**
 * The same check driven by an animation state instead of a plain Float: the caller doesn't read the
 * state in composition per frame, and the transform updates in the graphics layer only. Existence
 * still tracks whether the check has started showing, so an unselected row removes the node as before.
 */
@Composable
fun SelectionCheck(progress: State<Float>, modifier: Modifier = Modifier, iconSize: Dp = 24.dp) {
    val shown by remember(progress) { derivedStateOf { progress.value > 0.01f } }
    if (!shown) return
    SelectionCheckSurface({ progress.value }, modifier, iconSize)
}

@Composable
private fun SelectionCheckSurface(progress: () -> Float, modifier: Modifier, iconSize: Dp) {
    Surface(
        color = MaterialTheme.colorScheme.primary,
        shape = MaterialShapes.Cookie9Sided.toShape(),
        modifier = modifier.graphicsLayer {
            val p = progress()
            scaleX = p
            scaleY = p
            rotationZ = (1f - p) * -120f
        },
    ) {
        Icon(
            painterResource(R.drawable.ic_check),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onPrimary,
            modifier = Modifier.wrapContentSize().size(iconSize),
        )
    }
}
