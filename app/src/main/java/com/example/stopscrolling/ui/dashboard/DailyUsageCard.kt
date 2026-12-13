package com.example.stopscrolling.ui.dashboard

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.example.stopscrolling.R
import com.example.stopscrolling.ui.overlay.formatDuration
import com.example.stopscrolling.ui.theme.StopScrollingTheme

/**
 * Dashboard card displaying today's total phone usage (US-27),
 * or a revoked-permission fallback with a Settings button.
 *
 * PC-03: Provides accessible headings, meaningful click labels,
 * minimum touch targets, and support for larger font sizes.
 */
@Composable
fun DailyUsageCard(
    state: DailyUsageUiState,
    onOpenUsageSettings: () -> Unit,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null
) {
    if (!state.hasUsagePermission) {
        Card(
            modifier = modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.errorContainer,
                contentColor = MaterialTheme.colorScheme.onErrorContainer
            )
        ) {
            Column(
                modifier = Modifier.padding(16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Top
                ) {
                    Icon(
                        imageVector = Icons.Default.Warning,
                        contentDescription = null
                    )

                    Spacer(Modifier.width(8.dp))

                    Text(
                        text = stringResource(
                            R.string.daily_usage_card_title
                        ),
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier
                            .weight(1f)
                            .semantics { heading() }
                    )
                }

                Spacer(Modifier.height(8.dp))

                Text(
                    text = stringResource(
                        R.string.daily_usage_permission_missing
                    ),
                    style = MaterialTheme.typography.bodyMedium
                )

                Spacer(Modifier.height(12.dp))

                Button(
                    onClick = onOpenUsageSettings,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                ) {
                    Text(
                        stringResource(
                            R.string.daily_usage_open_settings
                        )
                    )
                }
            }
        }
    } else {
        val cardColors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer
        )

        if (onClick != null) {
            val actionLabel = stringResource(
                R.string.accessibility_open_usage_breakdown
            )

            Card(
                onClick = onClick,
                modifier = modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .semantics {
                        onClick(label = actionLabel) {
                            onClick()
                            true
                        }
                    },
                colors = cardColors
            ) {
                DailyUsageCardContent(
                    state = state,
                    showBreakdownHint = true
                )
            }
        } else {
            Card(
                modifier = modifier.fillMaxWidth(),
                colors = cardColors
            ) {
                DailyUsageCardContent(
                    state = state,
                    showBreakdownHint = false
                )
            }
        }
    }
}

@Composable
private fun DailyUsageCardContent(
    state: DailyUsageUiState,
    showBreakdownHint: Boolean
) {
    Column(
        modifier = Modifier.padding(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top
        ) {
            Text(
                text = stringResource(
                    R.string.daily_usage_card_title
                ),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier
                    .weight(1f)
                    .semantics { heading() }
            )

            if (showBreakdownHint) {
                Spacer(Modifier.width(8.dp))

                Icon(
                    imageVector =
                        Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null
                )
            }
        }

        Spacer(Modifier.height(4.dp))

        Text(
            text = if (state.isLoading) {
                stringResource(R.string.daily_usage_loading)
            } else {
                formatDuration(state.totalMinutes)
            },
            style = MaterialTheme.typography.headlineMedium
        )

        Spacer(Modifier.height(4.dp))

        Text(
            text = stringResource(
                if (showBreakdownHint) {
                    R.string.daily_usage_card_subtitle_clickable
                } else {
                    R.string.daily_usage_card_subtitle
                }
            ),
            style = MaterialTheme.typography.bodySmall
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun DailyUsageCardPreview() {
    StopScrollingTheme {
        DailyUsageCard(
            state = DailyUsageUiState(
                totalMinutes = 134,
                isLoading = false
            ),
            onOpenUsageSettings = {},
            onClick = {}
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun DailyUsageCardPermissionRevokedPreview() {
    StopScrollingTheme {
        DailyUsageCard(
            state = DailyUsageUiState(
                isLoading = false,
                hasUsagePermission = false
            ),
            onOpenUsageSettings = {}
        )
    }
}

@Preview(
    showBackground = true,
    fontScale = 2f
)
@Composable
private fun DailyUsageCardLargeFontPreview() {
    StopScrollingTheme {
        DailyUsageCard(
            state = DailyUsageUiState(
                totalMinutes = 134,
                isLoading = false
            ),
            onOpenUsageSettings = {},
            onClick = {}
        )
    }
}
