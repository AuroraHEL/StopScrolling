package com.example.stopscrolling.ui.statistics

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.example.stopscrolling.R
import com.example.stopscrolling.data.DailyUsage
import com.example.stopscrolling.ui.theme.StopScrollingTheme
import com.example.stopscrolling.usage.MonthlyChartDataBuilder
import com.example.stopscrolling.usage.WeeklyChartDataBuilder
import java.util.Calendar
import java.util.TimeZone

internal fun statisticsPeriodTestTag(
    period: StatisticsPeriod
): String =
    "statistics_period_${period.name.lowercase()}"

internal const val STATISTICS_LOADING_TAG =
    "statistics_loading"

/**
 * Statistics screen (US-29): a Week / Month toggle
 * and the matching bar chart.
 *
 * The no-data message of an empty week or month is drawn
 * by the chart itself ([WeeklyBarChart] and [MonthlyBarChart]),
 * so this screen only adds the loading and error states.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StatisticsScreen(
    state: StatisticsUiState,
    onBack: () -> Unit,
    onSelectPeriod: (StatisticsPeriod) -> Unit,
    onRetry: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(
                            R.string.statistics_title
                        ),
                        modifier = Modifier.semantics {
                            heading()
                        }
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector =
                                Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription =
                                stringResource(R.string.back)
                        )
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp)
        ) {
            PeriodToggle(
                selected = state.selectedPeriod,
                onSelect = onSelectPeriod
            )

            Spacer(Modifier.height(16.dp))

            val weekly = state.weekly
            val monthly = state.monthly

            when {
                state.isLoading ->
                    LoadingState()

                state.hasError ->
                    ErrorState(onRetry = onRetry)

                state.selectedPeriod == StatisticsPeriod.WEEK &&
                        weekly != null ->
                    WeeklyBarChart(data = weekly)

                state.selectedPeriod == StatisticsPeriod.MONTH &&
                        monthly != null ->
                    MonthlyBarChart(data = monthly)

                else -> Unit
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PeriodToggle(
    selected: StatisticsPeriod,
    onSelect: (StatisticsPeriod) -> Unit
) {
    val options = listOf(
        StatisticsPeriod.WEEK to
                R.string.statistics_period_week,

        StatisticsPeriod.MONTH to
                R.string.statistics_period_month
    )

    // PC-03: Adapt the period selector to narrow screens
    // and large accessibility font sizes.
    BoxWithConstraints(
        modifier = Modifier.fillMaxWidth()
    ) {
        val fontScale = LocalDensity.current.fontScale

        val useVerticalLayout =
            maxWidth < 280.dp || fontScale >= 1.5f

        if (useVerticalLayout) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .selectableGroup(),
                verticalArrangement =
                    Arrangement.spacedBy(4.dp)
            ) {
                options.forEach { (period, labelRes) ->

                    // The entire row acts as one radio button.
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag(
                                statisticsPeriodTestTag(period)
                            )
                            .selectable(
                                selected = period == selected,
                                onClick = {
                                    onSelect(period)
                                },
                                role = Role.RadioButton
                            )
                            .padding(
                                horizontal = 8.dp,
                                vertical = 4.dp
                            ),
                        verticalAlignment =
                            Alignment.CenterVertically,
                        horizontalArrangement =
                            Arrangement.spacedBy(12.dp)
                    ) {
                        RadioButton(
                            selected = period == selected,
                            onClick = null
                        )

                        Text(
                            text = stringResource(labelRes),
                            style =
                                MaterialTheme.typography.bodyLarge,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        } else {
            // Preserve the original single-choice segmented
            // control at normal font sizes.
            SingleChoiceSegmentedButtonRow(
                modifier = Modifier.fillMaxWidth()
            ) {
                options.forEachIndexed {
                        index, (period, labelRes) ->

                    SegmentedButton(
                        selected = period == selected,
                        onClick = {
                            onSelect(period)
                        },
                        shape = SegmentedButtonDefaults.itemShape(
                            index = index,
                            count = options.size
                        ),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag(
                                statisticsPeriodTestTag(period)
                            ),
                        label = {
                            Text(stringResource(labelRes))
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun LoadingState() {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 48.dp)
            .testTag(STATISTICS_LOADING_TAG),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        CircularProgressIndicator()

        Spacer(Modifier.height(16.dp))

        // PC-03: Announce the loading status to screen readers.
        Text(
            text = stringResource(
                R.string.statistics_loading
            ),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.semantics {
                liveRegion = LiveRegionMode.Polite
            }
        )
    }
}

@Composable
private fun ErrorState(
    onRetry: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor =
                MaterialTheme.colorScheme.errorContainer,
            contentColor =
                MaterialTheme.colorScheme.onErrorContainer
        )
    ) {
        Column(
            modifier = Modifier.padding(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement =
                    Arrangement.spacedBy(8.dp)
            ) {
                // Decorative icon: the error text already
                // provides the accessible description.
                Icon(
                    imageVector = Icons.Default.Warning,
                    contentDescription = null
                )

                // PC-03: Announce errors and allow the
                // message to wrap at large font sizes.
                Text(
                    text = stringResource(
                        R.string.statistics_error
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier
                        .weight(1f)
                        .semantics {
                            liveRegion = LiveRegionMode.Polite
                        }
                )
            }

            Spacer(Modifier.height(12.dp))

            Button(
                onClick = onRetry,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
            ) {
                Text(
                    stringResource(R.string.statistics_retry)
                )
            }
        }
    }
}

// ---------- Previews ----------

private const val PREVIEW_MILLIS_PER_MINUTE = 60_000L

private fun previewState(
    period: StatisticsPeriod
): StatisticsUiState {
    val utc = TimeZone.getTimeZone("UTC")

    fun dayStart(day: Int): Long =
        Calendar.getInstance(utc).apply {
            set(2026, Calendar.DECEMBER, day, 0, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

    val now =
        dayStart(9) + 14 * 60 * PREVIEW_MILLIS_PER_MINUTE

    val archived = listOf(
        DailyUsage(
            dayStart(1),
            95 * PREVIEW_MILLIS_PER_MINUTE
        ),
        DailyUsage(
            dayStart(2),
            120 * PREVIEW_MILLIS_PER_MINUTE
        ),
        DailyUsage(
            dayStart(7),
            70 * PREVIEW_MILLIS_PER_MINUTE
        ),
        DailyUsage(
            dayStart(8),
            0L
        )
    )

    val live = 45 * PREVIEW_MILLIS_PER_MINUTE

    return StatisticsUiState(
        selectedPeriod = period,
        weekly = WeeklyChartDataBuilder.build(
            archived, live, now, utc
        ),
        monthly = MonthlyChartDataBuilder.build(
            archived, live, now, utc
        ),
        isLoading = false
    )
}

@Preview(showBackground = true)
@Composable
private fun StatisticsScreenWeekPreview() {
    StopScrollingTheme {
        StatisticsScreen(
            state = previewState(StatisticsPeriod.WEEK),
            onBack = {},
            onSelectPeriod = {}
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun StatisticsScreenMonthPreview() {
    StopScrollingTheme {
        StatisticsScreen(
            state = previewState(StatisticsPeriod.MONTH),
            onBack = {},
            onSelectPeriod = {}
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun StatisticsScreenLoadingPreview() {
    StopScrollingTheme {
        StatisticsScreen(
            state = StatisticsUiState(
                isLoading = true
            ),
            onBack = {},
            onSelectPeriod = {}
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun StatisticsScreenErrorPreview() {
    StopScrollingTheme {
        StatisticsScreen(
            state = StatisticsUiState(
                isLoading = false,
                hasError = true
            ),
            onBack = {},
            onSelectPeriod = {}
        )
    }
}
