package com.example.stopscrolling.ui.statistics

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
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

internal fun statisticsPeriodTestTag(period: StatisticsPeriod): String =
    "statistics_period_${period.name.lowercase()}"

internal const val STATISTICS_LOADING_TAG = "statistics_loading"

/**
 * Statistics screen (US-29): a Week / Month toggle and the matching bar chart.
 *
 * The no-data message of an empty week or month is drawn by the chart itself
 * ([WeeklyBarChart] and [MonthlyBarChart]), so this screen only adds the
 * loading and error states.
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
                        text = stringResource(R.string.statistics_title),
                        modifier = Modifier.semantics { heading() }
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.back)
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
                state.isLoading -> LoadingState()
                state.hasError -> ErrorState(onRetry = onRetry)
                state.selectedPeriod == StatisticsPeriod.WEEK && weekly != null ->
                    WeeklyBarChart(data = weekly)
                state.selectedPeriod == StatisticsPeriod.MONTH && monthly != null ->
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
        StatisticsPeriod.WEEK to R.string.statistics_period_week,
        StatisticsPeriod.MONTH to R.string.statistics_period_month
    )

    // The row of a single-choice toggle tells TalkBack which option is selected.
    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
        options.forEachIndexed { index, (period, labelRes) ->
            SegmentedButton(
                selected = period == selected,
                onClick = { onSelect(period) },
                shape = SegmentedButtonDefaults.itemShape(index = index, count = options.size),
                modifier = Modifier.testTag(statisticsPeriodTestTag(period)),
                label = { Text(stringResource(labelRes)) }
            )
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
        Text(
            text = stringResource(R.string.statistics_loading),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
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
            containerColor = MaterialTheme.colorScheme.errorContainer,
            contentColor = MaterialTheme.colorScheme.onErrorContainer
        )
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Warning,
                    contentDescription = null
                )
                Text(
                    text = stringResource(R.string.statistics_error),
                    style = MaterialTheme.typography.bodyMedium
                )
            }
            Spacer(Modifier.height(12.dp))
            Button(
                onClick = onRetry,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text(stringResource(R.string.statistics_retry))
            }
        }
    }
}

// ---------- Previews ----------

private const val PREVIEW_MILLIS_PER_MINUTE = 60_000L

private fun previewState(period: StatisticsPeriod): StatisticsUiState {
    val utc = TimeZone.getTimeZone("UTC")
    fun dayStart(day: Int): Long = Calendar.getInstance(utc).apply {
        set(2026, Calendar.DECEMBER, day, 0, 0, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    val now = dayStart(9) + 14 * 60 * PREVIEW_MILLIS_PER_MINUTE
    val archived = listOf(
        DailyUsage(dayStart(1), 95 * PREVIEW_MILLIS_PER_MINUTE),
        DailyUsage(dayStart(2), 120 * PREVIEW_MILLIS_PER_MINUTE),
        DailyUsage(dayStart(7), 70 * PREVIEW_MILLIS_PER_MINUTE),
        DailyUsage(dayStart(8), 0L)
    )
    val live = 45 * PREVIEW_MILLIS_PER_MINUTE

    return StatisticsUiState(
        selectedPeriod = period,
        weekly = WeeklyChartDataBuilder.build(archived, live, now, utc),
        monthly = MonthlyChartDataBuilder.build(archived, live, now, utc),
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
            state = StatisticsUiState(isLoading = true),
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
            state = StatisticsUiState(isLoading = false, hasError = true),
            onBack = {},
            onSelectPeriod = {}
        )
    }
}
