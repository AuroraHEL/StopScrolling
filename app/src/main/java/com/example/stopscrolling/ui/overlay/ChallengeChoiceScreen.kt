package com.example.stopscrolling.ui.overlay

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.example.stopscrolling.R
import com.example.stopscrolling.challenge.ChallengeType
import com.example.stopscrolling.ui.theme.StopScrollingTheme

/** Name of a challenge, as shown on the buttons of the choice screen. */
@StringRes
internal fun ChallengeType.labelRes(): Int = when (this) {
    ChallengeType.MATH -> R.string.challenge_math_option
    ChallengeType.WALKING -> R.string.challenge_walking_option
}

/**
 * Shown when more than one challenge is available (US-03):
 * the user picks the one they want to do.
 * [onCancel] goes back to the soft limit screen.
 */
@Composable
fun ChallengeChoiceScreen(
    challenges: List<ChallengeType>,
    onChoose: (ChallengeType) -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .systemBarsPadding()
                // PC-03: Keep every challenge and the Back
                // button reachable at large font sizes.
                .verticalScroll(rememberScrollState())
                .padding(
                    horizontal = 24.dp,
                    vertical = 32.dp
                ),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = stringResource(
                    R.string.challenge_choice_title
                ),
                style = MaterialTheme.typography.headlineMedium,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics {
                        heading()
                    }
            )

            Spacer(Modifier.height(12.dp))

            Text(
                text = stringResource(
                    R.string.challenge_choice_message
                ),
                style = MaterialTheme.typography.bodyLarge,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(Modifier.height(32.dp))

            challenges.forEach { challenge ->
                Button(
                    onClick = {
                        onChoose(challenge)
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                ) {
                    // PC-03: Allow challenge labels to wrap
                    // instead of truncating at large font sizes.
                    Text(
                        text = stringResource(
                            challenge.labelRes()
                        ),
                        textAlign = TextAlign.Center
                    )
                }

                Spacer(Modifier.height(12.dp))
            }

            OutlinedButton(
                onClick = onCancel,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
            ) {
                Text(
                    text = stringResource(R.string.back),
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

/**
 * Shown when none of the challenges can be used right now,
 * for example when the only enabled one needs a permission
 * that was denied.
 */
@Composable
fun NoChallengeAvailableScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .systemBarsPadding()
                // PC-03: Keep the message and Back button
                // reachable at large font sizes.
                .verticalScroll(rememberScrollState())
                .padding(
                    horizontal = 24.dp,
                    vertical = 32.dp
                ),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = stringResource(
                    R.string.challenge_none_title
                ),
                style = MaterialTheme.typography.headlineMedium,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics {
                        heading()
                    }
            )

            Spacer(Modifier.height(12.dp))

            // PC-03: Expose changes to the unavailable
            // challenge message through a polite live region.
            Text(
                text = stringResource(
                    R.string.challenge_none_message
                ),
                style = MaterialTheme.typography.bodyLarge,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics {
                        liveRegion = LiveRegionMode.Polite
                    }
            )

            Spacer(Modifier.height(32.dp))

            Button(
                onClick = onBack,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
            ) {
                Text(
                    text = stringResource(R.string.back),
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

// ---------- Previews ----------

@Preview(
    name = "Challenge Choice",
    showBackground = true
)
@Composable
private fun ChallengeChoiceScreenPreview() {
    StopScrollingTheme {
        ChallengeChoiceScreen(
            challenges = listOf(
                ChallengeType.MATH,
                ChallengeType.WALKING
            ),
            onChoose = {},
            onCancel = {}
        )
    }
}

@Preview(
    name = "Challenge Choice - Large Font 200%",
    showBackground = true,
    fontScale = 2.0f,
    widthDp = 320,
    heightDp = 640
)
@Composable
private fun ChallengeChoiceScreenLargeFontPreview() {
    StopScrollingTheme {
        ChallengeChoiceScreen(
            challenges = listOf(
                ChallengeType.MATH,
                ChallengeType.WALKING
            ),
            onChoose = {},
            onCancel = {}
        )
    }
}

@Preview(
    name = "No Challenge Available",
    showBackground = true
)
@Composable
private fun NoChallengeAvailableScreenPreview() {
    StopScrollingTheme {
        NoChallengeAvailableScreen(
            onBack = {}
        )
    }
}

@Preview(
    name = "No Challenge Available - Large Font 200%",
    showBackground = true,
    fontScale = 2.0f,
    widthDp = 320,
    heightDp = 640
)
@Composable
private fun NoChallengeAvailableScreenLargeFontPreview() {
    StopScrollingTheme {
        NoChallengeAvailableScreen(
            onBack = {}
        )
    }
}
