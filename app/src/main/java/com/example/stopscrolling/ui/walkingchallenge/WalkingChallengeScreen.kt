package com.example.stopscrolling.ui.walkingchallenge

import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.stopscrolling.R
import com.example.stopscrolling.pedometer.WalkingChallengeConfig
import com.example.stopscrolling.ui.theme.StopScrollingTheme

internal const val WALKING_CHALLENGE_STEPS_TEXT_TAG = "walking_challenge_steps_text"
internal const val WALKING_CHALLENGE_PROGRESS_BAR_TAG = "walking_challenge_progress_bar"
internal const val WALKING_CHALLENGE_CANCEL_BUTTON_TAG = "walking_challenge_cancel_button"
internal const val WALKING_CHALLENGE_COMPLETED_TAG = "walking_challenge_completed"
internal const val WALKING_CHALLENGE_UNAVAILABLE_TAG = "walking_challenge_unavailable"

/**
 * Stateful container that binds [WalkingChallengeViewModel] to [WalkingChallengeScreen] (US-20).
 *
 * Automatically starts the step counter when entering composition, stops it on disposal or cancel,
 * and invokes [onCompleted] at most once when the target step count is reached.
 */
@Composable
fun WalkingChallengeContainer(
    viewModel: WalkingChallengeViewModel,
    onCancel: () -> Unit,
    onCompleted: () -> Unit,
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val latestOnCompleted by rememberUpdatedState(onCompleted)

    DisposableEffect(viewModel) {
        viewModel.startChallenge()
        onDispose {
            viewModel.cancelChallenge()
        }
    }

    LaunchedEffect(state.isCompleted) {
        if (state.isCompleted && viewModel.consumeCompletionIfNeeded()) {
            latestOnCompleted()
        }
    }

    WalkingChallengeScreen(
        state = state,
        onCancel = {
            viewModel.cancelChallenge()
            onCancel()
        },
        modifier = modifier
    )
}

/**
 * Walking challenge screen (US-20) showing live step progress ('x / N steps') with a progress bar,
 * completion feedback, missing-sensor fallback, and a cancel button that returns to overlay choices.
 */
@Composable
fun WalkingChallengeScreen(
    state: WalkingChallengeUiState,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (LocalOnBackPressedDispatcherOwner.current != null) {
        BackHandler(enabled = true) {
        }
    }

    Surface(
        modifier = modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(if (LocalDensity.current.fontScale >= 1.5f) 12.dp else 24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = stringResource(R.string.walking_challenge_title),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                modifier = Modifier.semantics { heading() }
            )

            Spacer(Modifier.height(8.dp))

            Text(
                text = stringResource(R.string.walking_challenge_subtitle, state.targetSteps),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )

            Spacer(Modifier.height(24.dp))

            if (state.isSensorUnavailable) {
                SensorUnavailableCard(onBackToChoices = onCancel)
            } else {
                StepProgressCard(state = state)

                if (!state.isCompleted) {
                    Spacer(Modifier.height(24.dp))

                    OutlinedButton(
                        onClick = onCancel,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag(WALKING_CHALLENGE_CANCEL_BUTTON_TAG)
                    ) {
                        Text(
                            text = stringResource(R.string.walking_challenge_cancel),
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StepProgressCard(state: WalkingChallengeUiState) {
    val progressDescription = stringResource(
        R.string.walking_challenge_progress_description,
        state.stepsTaken,
        state.targetSteps,
        state.progressPercent
    )

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = if (state.isCompleted) {
                MaterialTheme.colorScheme.primaryContainer
            } else {
                MaterialTheme.colorScheme.surfaceContainerLow
            }
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(if (LocalDensity.current.fontScale >= 1.5f) 12.dp else 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (state.isCompleted) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag(WALKING_CHALLENGE_COMPLETED_TAG)
                        .semantics { liveRegion = LiveRegionMode.Polite },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)
                ) {
                    Icon(
                        imageVector = Icons.Default.CheckCircle,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(28.dp)
                    )
                    Text(
                        text = stringResource(R.string.walking_challenge_completed_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.weight(1f).semantics { heading() }
                    )
                }

                Spacer(Modifier.height(12.dp))
            }

            Text(
                text = stringResource(
                    R.string.walking_challenge_steps_progress,
                    state.stepsTaken,
                    state.targetSteps
                ),
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = if (state.isCompleted) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
                textAlign = TextAlign.Center,
                modifier = Modifier.testTag(WALKING_CHALLENGE_STEPS_TEXT_TAG)
            )

            Spacer(Modifier.height(16.dp))

            LinearProgressIndicator(
                progress = { state.progress.coerceIn(0f, 1f) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(12.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .testTag(WALKING_CHALLENGE_PROGRESS_BAR_TAG)
                    .semantics {
                        contentDescription = progressDescription
                    }
            )

            Spacer(Modifier.height(12.dp))

            if (state.isCompleted) {
                Text(
                    text = stringResource(R.string.walking_challenge_completed_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    textAlign = TextAlign.Center
                )
            } else {
                Text(
                    text = pluralStringResource(
                        R.plurals.walking_challenge_steps_remaining,
                        state.remainingSteps,
                        state.remainingSteps
                    ),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary,
                    textAlign = TextAlign.Center
                )

                Spacer(Modifier.height(4.dp))

                Text(
                    text = stringResource(R.string.walking_challenge_keep_walking),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

@Composable
private fun SensorUnavailableCard(onBackToChoices: () -> Unit) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag(WALKING_CHALLENGE_UNAVAILABLE_TAG),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.errorContainer,
            contentColor = MaterialTheme.colorScheme.onErrorContainer
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(if (LocalDensity.current.fontScale >= 1.5f) 12.dp else 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)
            ) {
                Icon(
                    imageVector = Icons.Default.Warning,
                    contentDescription = null
                )
                Text(
                    text = stringResource(R.string.walking_challenge_sensor_unavailable_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f).semantics { heading() }
                )
            }

            Spacer(Modifier.height(8.dp))

            Text(
                text = stringResource(R.string.walking_challenge_sensor_unavailable_message),
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
            )

            Spacer(Modifier.height(16.dp))

            Button(
                onClick = onBackToChoices,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag(WALKING_CHALLENGE_CANCEL_BUTTON_TAG)
            ) {
                Text(
                    text = stringResource(R.string.walking_challenge_back_to_choices),
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun WalkingChallengeTrackingPreview() {
    StopScrollingTheme {
        WalkingChallengeScreen(
            state = WalkingChallengeUiState(
                stepsTaken = 42,
                targetSteps = WalkingChallengeConfig.TARGET_STEPS,
                progress = 0.42f,
                isTracking = true
            ),
            onCancel = {}
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun WalkingChallengeCompletedPreview() {
    StopScrollingTheme {
        WalkingChallengeScreen(
            state = WalkingChallengeUiState(
                stepsTaken = WalkingChallengeConfig.TARGET_STEPS,
                targetSteps = WalkingChallengeConfig.TARGET_STEPS,
                progress = 1f,
                isCompleted = true
            ),
            onCancel = {}
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun WalkingChallengeSensorUnavailablePreview() {
    StopScrollingTheme {
        WalkingChallengeScreen(
            state = WalkingChallengeUiState(
                targetSteps = WalkingChallengeConfig.TARGET_STEPS,
                isSensorUnavailable = true
            ),
            onCancel = {}
        )
    }
}

@Preview(name = "Walking - Large Font 200%", showBackground = true,
    fontScale = 2f, widthDp = 320, heightDp = 640)
@Composable
private fun WalkingChallengeLargeFontPreview() {
    WalkingChallengeTrackingPreview()
}

@Preview(name = "Sensor Unavailable - Large Font 200%", showBackground = true,
    fontScale = 2f, widthDp = 320, heightDp = 640)
@Composable
private fun WalkingChallengeUnavailableLargeFontPreview() {
    WalkingChallengeSensorUnavailablePreview()
}
