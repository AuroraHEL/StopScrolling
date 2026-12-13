package com.example.stopscrolling.ui.dashboard

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.example.stopscrolling.R
import com.example.stopscrolling.ui.theme.StopScrollingTheme
import com.example.stopscrolling.usage.StreakCalculator

private const val MILLIS_PER_MINUTE = 60_000L

/**
 * Dashboard card with the daily streak (US-31).
 *
 * Without any group, a short message explains how to start a streak.
 * With groups, it shows the number of completed streak days.
 *
 * PC-03: Groups related content for screen readers, avoids redundant
 * decorative icon announcements, and supports larger font sizes.
 */
@Composable
fun StreakCard(
    state: StreakUiState,
    hasGroups: Boolean,
    modifier: Modifier = Modifier
) {
    val limitMinutes =
        (StreakCalculator.STREAK_LIMIT_MILLIS / MILLIS_PER_MINUTE).toInt()

    Card(
        modifier = modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {},
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer,
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.Top
        ) {
            // PC-03: Decorative icon; the title already explains its meaning.
            Icon(
                imageVector = Icons.Default.Star,
                contentDescription = null
            )

            Spacer(Modifier.width(12.dp))

            // PC-03: Allow text to wrap within the available width.
            Column(
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    text = stringResource(R.string.streak_title),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.semantics {
                        heading()
                    }
                )

                Spacer(Modifier.height(4.dp))

                when {
                    state.isLoading -> {
                        Text(
                            text = stringResource(
                                R.string.streak_loading
                            ),
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }

                    !hasGroups -> {
                        Text(
                            text = stringResource(
                                R.string.streak_no_group_message,
                                limitMinutes
                            ),
                            style = MaterialTheme.typography.bodySmall
                        )
                    }

                    else -> {
                        Text(
                            text = pluralStringResource(
                                R.plurals.streak_days,
                                state.streakDays,
                                state.streakDays
                            ),
                            style = MaterialTheme.typography.headlineSmall
                        )

                        Spacer(Modifier.height(4.dp))

                        Text(
                            text = stringResource(
                                if (state.streakDays > 0) {
                                    R.string.streak_subtitle
                                } else {
                                    R.string.streak_subtitle_empty
                                },
                                limitMinutes
                            ),
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun StreakCardPreview() {
    StopScrollingTheme {
        StreakCard(
            state = StreakUiState(
                streakDays = 4,
                isLoading = false
            ),
            hasGroups = true
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun StreakCardNoGroupPreview() {
    StopScrollingTheme {
        StreakCard(
            state = StreakUiState(isLoading = false),
            hasGroups = false
        )
    }
}

@Preview(
    showBackground = true,
    fontScale = 2f
)
@Composable
private fun StreakCardLargeFontPreview() {
    StopScrollingTheme {
        StreakCard(
            state = StreakUiState(
                streakDays = 4,
                isLoading = false
            ),
            hasGroups = true
        )
    }
}
