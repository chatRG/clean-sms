package com.praveenpuglia.cleansms.ui.onboarding

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.praveenpuglia.cleansms.R
import com.praveenpuglia.cleansms.ui.adaptive.readableWidth
import com.praveenpuglia.cleansms.ui.rememberReducedMotion
import com.praveenpuglia.cleansms.ui.stampSpatialSpec
import com.praveenpuglia.cleansms.ui.theme.Spacing

data class OnboardingUiState(
    val isDefaultSmsApp: Boolean = false,
    val isBatteryOptimizationIgnored: Boolean = false,
)

object OnboardingTestTags {
    const val SET_DEFAULT = "onboarding_set_default"
    const val ALLOW_BACKGROUND = "onboarding_allow_background"
    const val CONTINUE = "onboarding_continue"
}

private val StepBadgeSize = 32.dp

/** Step descriptions line up with their titles, past the badge and the row gap. */
private val StepTextStart = StepBadgeSize + Spacing.Md

@Composable
fun OnboardingScreen(
    state: OnboardingUiState,
    onSetDefault: () -> Unit,
    onAllowBackground: () -> Unit,
    onContinue: () -> Unit,
) {
    Surface(color = MaterialTheme.colorScheme.surface) {
        Column(Modifier.fillMaxSize().safeDrawingPadding()) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .readableWidth(max = 600.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = Spacing.Page),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Spacer(Modifier.height(Spacing.Xxl))
                val logoDescription = stringResource(R.string.onboarding_logo_description)
                // The logo lands on a soft burst that spins into place: a friendly hello, once, in ~190ms
                val reducedMotion = rememberReducedMotion()
                val entrance = remember { Animatable(if (reducedMotion) 1f else 0f) }
                val entranceSpec = spring<Float>(dampingRatio = 0.8f, stiffness = 700f)
                LaunchedEffect(Unit) {
                    if (reducedMotion) entrance.snapTo(1f) else entrance.animateTo(1f, entranceSpec)
                }
                Box(contentAlignment = Alignment.Center) {
                Box(
                    Modifier
                        .size(120.dp)
                        .graphicsLayer {
                            scaleX = 0.5f + 0.5f * entrance.value
                            scaleY = 0.5f + 0.5f * entrance.value
                            rotationZ = (1f - entrance.value) * -150f
                        }
                        .background(MaterialTheme.colorScheme.primaryContainer, MaterialShapes.SoftBurst.toShape()),
                )
                Box(
                    modifier = Modifier
                        .size(80.dp)
                        .graphicsLayer {
                            scaleX = 0.8f + 0.2f * entrance.value
                            scaleY = 0.8f + 0.2f * entrance.value
                        }
                        .clip(CircleShape)
                        .semantics { contentDescription = logoDescription },
                ) {
                    Image(
                        painter = painterResource(R.mipmap.ic_launcher_background),
                        contentDescription = null,
                        modifier = Modifier.fillMaxSize(),
                    )
                    Image(
                        painter = painterResource(R.mipmap.ic_launcher_foreground),
                        contentDescription = null,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                }
                Spacer(Modifier.height(Spacing.Xl))
                Text(
                    text = stringResource(R.string.onboarding_title),
                    style = MaterialTheme.typography.headlineMediumEmphasized,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(Spacing.Md))
                Text(
                    text = stringResource(R.string.onboarding_description),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyLarge,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = Spacing.Sm),
                )
                Spacer(Modifier.height(Spacing.Xxl))
                SetupStep(
                    number = 1,
                    title = stringResource(R.string.onboarding_default_title),
                    description = stringResource(R.string.onboarding_default_description),
                    completed = state.isDefaultSmsApp,
                ) {
                    if (state.isDefaultSmsApp) {
                        CompletedStepAction(OnboardingTestTags.SET_DEFAULT)
                    } else {
                        FilledTonalButton(
                            onClick = onSetDefault,
                            shapes = ButtonDefaults.shapes(),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag(OnboardingTestTags.SET_DEFAULT),
                        ) {
                            Text(stringResource(R.string.onboarding_set_default))
                        }
                    }
                }
                Spacer(Modifier.height(Spacing.Md))
                SetupStep(
                    number = 2,
                    title = stringResource(R.string.onboarding_background_title),
                    description = stringResource(R.string.onboarding_background_description),
                    completed = state.isBatteryOptimizationIgnored,
                ) {
                    if (state.isBatteryOptimizationIgnored) {
                        CompletedStepAction(OnboardingTestTags.ALLOW_BACKGROUND)
                    } else {
                        FilledTonalButton(
                            onClick = onAllowBackground,
                            shapes = ButtonDefaults.shapes(),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag(OnboardingTestTags.ALLOW_BACKGROUND),
                        ) {
                            Text(stringResource(R.string.onboarding_allow))
                        }
                    }
                }
                Spacer(Modifier.height(Spacing.Xl))
                Text(
                    text = stringResource(R.string.onboarding_privacy_note),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = Spacing.Lg),
                )
                Spacer(Modifier.height(Spacing.Xxl))
            }

            Button(
                onClick = onContinue,
                enabled = state.isDefaultSmsApp, // background access can wait: a banner keeps asking for it
                shapes = ButtonDefaults.shapesFor(ButtonDefaults.MediumContainerHeight),
                contentPadding = ButtonDefaults.contentPaddingFor(ButtonDefaults.MediumContainerHeight),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = Spacing.Page, vertical = Spacing.Lg)
                    .heightIn(ButtonDefaults.MediumContainerHeight)
                    .testTag(OnboardingTestTags.CONTINUE),
            ) {
                Text(
                    text = stringResource(R.string.onboarding_continue),
                    style = ButtonDefaults.textStyleFor(ButtonDefaults.MediumContainerHeight),
                )
            }
        }
    }
}

@Composable
private fun SetupStep(
    number: Int,
    title: String,
    description: String,
    completed: Boolean,
    action: @Composable () -> Unit,
) {
    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(Spacing.Lg)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.Md),
            ) {
                // The step number turns into a check stamped on a cookie shape once the step is done
                val reducedMotion = rememberReducedMotion()
                val done by animateFloatAsState(
                    if (completed) 1f else 0f,
                    if (reducedMotion) snap() else stampSpatialSpec(),
                    label = "stepDone",
                )
                val density = LocalDensity.current
                CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale = 1f)) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(StepBadgeSize)
                            .graphicsLayer { rotationZ = done * 360f / 9 } // a ninth of a turn lands the cookie on its own outline
                            .background(
                                if (completed) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.secondaryContainer,
                                if (completed) MaterialShapes.Cookie9Sided.toShape() else CircleShape,
                            ),
                    ) {
                        if (completed) {
                            Icon(
                                painterResource(R.drawable.ic_check),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                modifier = Modifier.size(18.dp).graphicsLayer {
                                    rotationZ = -done * 360f / 9
                                    scaleX = done
                                    scaleY = done
                                },
                            )
                        } else {
                            Text(
                                text = number.toString(),
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                style = MaterialTheme.typography.labelLargeEmphasized,
                            )
                        }
                    }
                }
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMediumEmphasized,
                    modifier = Modifier.weight(1f),
                )
            }
            Text(
                text = description,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(start = StepTextStart, top = Spacing.Sm),
            )
            Spacer(Modifier.height(Spacing.Lg))
            action()
        }
    }
}

/**
 * A finished step stops asking: its action collapses to a quiet check and label, so the footer
 * Continue stays the one filled call to action. The step keeps its test tag for instrumentation.
 */
@Composable
private fun CompletedStepAction(tag: String, modifier: Modifier = Modifier) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.Sm),
        modifier = modifier
            .testTag(tag)
            .semantics(mergeDescendants = true) {},
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_check),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.tertiary,
            modifier = Modifier.size(Spacing.Lg),
        )
        Text(
            text = stringResource(R.string.onboarding_completed),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
