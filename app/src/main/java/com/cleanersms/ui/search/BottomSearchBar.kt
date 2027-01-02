package com.cleanersms.ui.search

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.updateTransition
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.cleanersms.R
import com.cleanersms.ui.ComposeFab
import com.cleanersms.ui.MainNavigationBar
import com.cleanersms.ui.MainTab
import com.cleanersms.ui.components.AppIconButton
import com.cleanersms.ui.glassBorderColor
import com.cleanersms.ui.glassSurfaceColor
import com.cleanersms.ui.inbox.MainInboxTestTags
import com.cleanersms.ui.pageEffectsSpec
import com.cleanersms.ui.quickEffectsSpec
import com.cleanersms.ui.rememberReducedMotion
import com.cleanersms.ui.snappyEffectsSpec
import com.cleanersms.ui.snappySpatialSpec
import com.cleanersms.ui.theme.Spacing
import kotlinx.coroutines.delay

/** Geometry shared by the bottom search box and the search result list that has to clear it. */
object SearchBarLayout {
    val Height = 60.dp
    val HorizontalMargin = 12.dp
    val BottomMargin = 12.dp

    /** A little tighter than [BottomMargin] so the box hugs the IME when it is up. */
    val ImeGap = 8.dp

    /** Clear the box (height + bottom margin) with a little breathing room for the last result. */
    val ResultsPadding = 88.dp
}

private const val FOCUS_DELAY_MS = 70L

/**
 * The bottom search field: a full-width tonal pill in the same floating family as the nav bar.
 * Focus and the IME are requested shortly after the morph starts so the keyboard rise doesn't fight
 * the morph, and cleared as soon as search closes.
 */
@Composable
fun BottomSearchBar(
    query: String,
    onQueryChange: (String) -> Unit,
    onClose: () -> Unit,
    active: Boolean,
    modifier: Modifier = Modifier,
) {
    val focusRequester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    val searchLabel = stringResource(R.string.main_search)
    val placeholder = stringResource(R.string.main_search_hint)

    fun dismissInput() {
        focusManager.clearFocus()
        keyboard?.hide()
    }

    LaunchedEffect(active) {
        if (active) {
            // Let the morph get underway before the IME starts rising.
            delay(FOCUS_DELAY_MS)
            focusRequester.requestFocus()
            keyboard?.show()
        } else {
            dismissInput()
        }
    }

    Surface(
        modifier = modifier.height(SearchBarLayout.Height).testTag(MainInboxTestTags.SEARCH_BAR),
        shape = CircleShape,
        color = glassSurfaceColor(),
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(1.dp, glassBorderColor()),
        tonalElevation = 0.dp,
        shadowElevation = 6.dp,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().height(SearchBarLayout.Height).padding(start = Spacing.Md, end = Spacing.Xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                painterResource(R.drawable.ic_search),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
            BasicTextField(
                value = query,
                onValueChange = onQueryChange,
                singleLine = true,
                enabled = active,
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { dismissInput() }),
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = Spacing.Sm)
                    .heightIn(min = 48.dp)
                    .focusRequester(focusRequester)
                    .semantics { if (query.isEmpty()) contentDescription = searchLabel }
                    .testTag(MainInboxTestTags.SEARCH_INPUT),
                decorationBox = { inner ->
                    Box(contentAlignment = Alignment.CenterStart) {
                        if (query.isEmpty()) {
                            Text(
                                placeholder,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                style = MaterialTheme.typography.bodyLarge,
                            )
                        }
                        inner()
                    }
                },
            )
            if (query.isNotEmpty()) {
                AppIconButton(
                    onClick = { onQueryChange("") },
                    icon = painterResource(R.drawable.ic_close),
                    contentDescription = stringResource(R.string.main_clear_search),
                    enabled = active,
                    modifier = Modifier.testTag(MainInboxTestTags.CLEAR_SEARCH),
                )
            }
            AppIconButton(
                onClick = {
                    dismissInput()
                    onClose()
                },
                icon = painterResource(R.drawable.ic_arrow_back),
                contentDescription = stringResource(R.string.main_close_search),
                enabled = active,
                modifier = Modifier.testTag(MainInboxTestTags.SEARCH_CLOSE),
            )
        }
    }
}

/**
 * Places [BottomSearchBar] at the bottom of the window: above the IME while it is open (hugging it
 * with [SearchBarLayout.ImeGap]) and above the navigation bar when it is closed. Uses the union of
 * both insets so the keyboard is never counted twice.
 */
@Composable
fun BottomSearchBarDock(
    query: String,
    onQueryChange: (String) -> Unit,
    onClose: () -> Unit,
    active: Boolean,
    modifier: Modifier = Modifier,
    barModifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val imeVisible = WindowInsets.ime.getBottom(density) > 0
    val bottomMargin = if (imeVisible) SearchBarLayout.ImeGap else SearchBarLayout.BottomMargin
    Box(
        modifier = modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.ime.union(WindowInsets.navigationBars))
            .padding(
                start = SearchBarLayout.HorizontalMargin,
                end = SearchBarLayout.HorizontalMargin,
                bottom = bottomMargin,
            ),
    ) {
        BottomSearchBar(
            query = query,
            onQueryChange = onQueryChange,
            onClose = onClose,
            active = active,
            modifier = barModifier.fillMaxWidth(),
        )
    }
}

/**
 * Compact-width bottom bar host: the nav pill + compose FAB morph into the full-width search box
 * (and back) with a calm 200ms ease, using scale/alpha/translation around the bottom centre so the
 * content above never jumps. The same layer also slides the nav row down out of sight while the
 * user scrolls a list ([hidden]) and brings it back with the reverse move; [hidden] is never
 * applied while searching. The nav row is disabled and then removed once it has faded, so nothing
 * underneath the search box or off-screen stays clickable.
 */
@Composable
fun SearchMorphBottomBar(
    searchMode: Boolean,
    selected: MainTab,
    searchQuery: String,
    onSelect: (MainTab) -> Unit,
    onSearch: () -> Unit,
    onSettings: () -> Unit,
    onCloseSearch: () -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onCompose: () -> Unit,
    modifier: Modifier = Modifier,
    hidden: Boolean = false,
) {
    val reducedMotion = rememberReducedMotion()
    val transition = updateTransition(targetState = searchMode, label = "bottomSearchMorph")
    val morphSpec = if (reducedMotion) snap<Float>() else pageEffectsSpec<Float>()
    val navProgress by transition.animateFloat(
        transitionSpec = { morphSpec },
        label = "navProgress",
    ) { searching -> if (searching) 0f else 1f }
    val searchProgress by transition.animateFloat(
        transitionSpec = { morphSpec },
        label = "searchProgress",
    ) { searching -> if (searching) 1f else 0f }
    val hideProgress by animateFloatAsState(
        targetValue = if (hidden && !searchMode) 1f else 0f,
        animationSpec = if (reducedMotion) snap<Float>() else pageEffectsSpec(),
        label = "navScrollHide",
    )
    // Stay composed while the row slides out or back in; drop it once fully hidden so nothing
    // off-screen remains clickable or reachable by accessibility.
    val navComposed by remember(searchMode, hidden) {
        derivedStateOf {
            (!searchMode && !hidden) || hideProgress < 0.995f || (searchMode && navProgress > 0.001f)
        }
    }

    Box(modifier = modifier.fillMaxWidth()) {
        if (navComposed) {
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .padding(
                        start = SearchBarLayout.HorizontalMargin,
                        end = SearchBarLayout.HorizontalMargin,
                        bottom = SearchBarLayout.BottomMargin,
                    )
                    .graphicsLayer {
                        val nav = navProgress.coerceIn(0f, 1f)
                        val hide = hideProgress.coerceIn(0f, 1f)
                        alpha = nav * (1f - hide)
                        val reveal = 0.96f + 0.04f * (1f - hide)
                        scaleX = (0.88f + 0.12f * nav) * reveal
                        scaleY = (0.90f + 0.10f * nav) * reveal
                        translationY = (1f - nav) * 10.dp.toPx() +
                            if (reducedMotion) 0f else hide * 140.dp.toPx()
                        transformOrigin = TransformOrigin(0.5f, 1f)
                    },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                MainNavigationBar(
                    selected = selected,
                    onSelect = onSelect,
                    searchSelected = searchMode,
                    onSearch = onSearch,
                    onSettings = onSettings,
                    enabled = !searchMode && !hidden,
                )
                ComposeFab(
                    onClick = { if (!searchMode && !hidden) onCompose() },
                    modifier = Modifier.testTag(MainInboxTestTags.FAB),
                )
            }
        }
        if (searchMode || searchProgress > 0.001f) {
            BottomSearchBarDock(
                query = searchQuery,
                onQueryChange = onSearchQueryChange,
                onClose = onCloseSearch,
                active = searchMode,
                modifier = Modifier.align(Alignment.BottomCenter),
                barModifier = Modifier.graphicsLayer {
                    val search = searchProgress.coerceIn(0f, 1f)
                    alpha = search
                    scaleX = 0.88f + 0.12f * search
                    scaleY = 0.90f + 0.10f * search
                    translationY = (1f - search) * 14.dp.toPx()
                    transformOrigin = TransformOrigin(0.5f, 1f)
                },
            )
        }
    }
}

/** Wide-layout search box: fades/scales in at the bottom of the content pane (no nav row to morph from). */
@Composable
fun AnimatedBottomSearchBar(
    visible: Boolean,
    query: String,
    onQueryChange: (String) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val reducedMotion = rememberReducedMotion()
    val enter = if (reducedMotion) {
        fadeIn(snap())
    } else {
        fadeIn(snappyEffectsSpec()) + scaleIn(
            animationSpec = snappySpatialSpec(),
            initialScale = 0.90f,
            transformOrigin = TransformOrigin(0.5f, 1f),
        )
    }
    val exit = if (reducedMotion) {
        fadeOut(snap())
    } else {
        fadeOut(quickEffectsSpec()) + scaleOut(
            animationSpec = snappySpatialSpec(),
            targetScale = 0.90f,
            transformOrigin = TransformOrigin(0.5f, 1f),
        )
    }
    AnimatedVisibility(
        visible = visible,
        enter = enter,
        exit = exit,
        modifier = modifier,
    ) {
        BottomSearchBarDock(
            query = query,
            onQueryChange = onQueryChange,
            onClose = onClose,
            active = visible,
        )
    }
}
