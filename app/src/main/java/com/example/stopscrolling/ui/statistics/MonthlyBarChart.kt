package com.example.stopscrolling.ui.statistics

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.example.stopscrolling.R
import com.example.stopscrolling.data.DailyUsage
import com.example.stopscrolling.ui.theme.StopScrollingTheme
import com.example.stopscrolling.usage.MonthlyBarWeek
import com.example.stopscrolling.usage.MonthlyChartData
import com.example.stopscrolling.usage.MonthlyChartDataBuilder
import java.util.Calendar
import java.util.TimeZone

private val MONTHLY_BAR_MAX_HEIGHT = 140.dp
private val MONTHLY_BAR_MIN_NON_ZERO_HEIGHT = 8.dp
private val MONTHLY_BAR_ZERO_HEIGHT = 3.dp
private val MONTHLY_NO_DATA_BOX_HEIGHT = 24.dp
private const val DAYS_PER_FULL_WEEK = 7

internal const val MONTHLY_CHART_SUMMARY_TAG = "monthly_chart_summary"
internal fun monthlyBarTestTag(weekNumber: Int): String = "monthly_bar_$weekNumber"

/**
 * Bar chart of the current month, one bar per calendar week (Monday to Sunday) (US-29).
 *
 * It has the same accessibility rules as [WeeklyBarChart]: each bar shows its value as text and
 * has a content description, a day without data is shown as 'no data' and never as a real 0,
 * and the chart has a text summary for screen readers.
 */
@Composable
fun MonthlyBarChart(
    data: MonthlyChartData,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        )
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = stringResource(R.string.monthly_chart_title),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.semantics { heading() }
            )

            Spacer(Modifier.height(4.dp))

            if (!data.hasAnyData) {
                MonthlyChartNoDataState()
            } else {
                MonthlyChartSummary(
                    totalRecordedMillis = data.totalRecordedMillis,
                    recordedDaysCount = data.recordedDaysCount
                )

                Spacer(Modifier.height(16.dp))

                // PC-03: Use a readable list when chart labels would be cramped.
                BoxWithConstraints(Modifier.fillMaxWidth()) {
                    if (LocalDensity.current.fontScale >= 1.5f || maxWidth < 280.dp) {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            data.weeks.forEach { week ->
                                MonthlyBarColumn(
                                    week = week,
                                    modifier = Modifier.fillMaxWidth(),
                                    expanded = true
                                )
                            }
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.Bottom
                        ) {
                            data.weeks.forEach { week ->
                                MonthlyBarColumn(
                                    week = week,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))

                MonthlyChartLegend()

                if (data.weeks.any { it.dayCount() < DAYS_PER_FULL_WEEK }) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = stringResource(R.string.monthly_chart_partial_weeks_note),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

// Number of days of this week that are inside the month (1 to 7).
private fun MonthlyBarWeek.dayCount(): Int = lastDayOfMonth - firstDayOfMonth + 1

@Composable
private fun MonthlyChartSummary(
    totalRecordedMillis: Long,
    recordedDaysCount: Int
) {
    val totalSpoken = formatSpokenUsageDurationMillis(totalRecordedMillis)
    val daysLabel = pluralStringResource(
        R.plurals.weekly_chart_recorded_days,
        recordedDaysCount,
        recordedDaysCount
    )
    val summaryDescription = stringResource(
        R.string.monthly_chart_summary_description,
        totalSpoken,
        daysLabel
    )

    Text(
        text = stringResource(R.string.monthly_chart_summary_visible, totalSpoken, daysLabel),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier
            .testTag(MONTHLY_CHART_SUMMARY_TAG)
            .clearAndSetSemantics {
                contentDescription = summaryDescription
            }
    )
}

@Composable
private fun MonthlyChartNoDataState() {
    val title = stringResource(R.string.monthly_chart_no_data_title)
    val subtitle = stringResource(R.string.monthly_chart_no_data_subtitle)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 24.dp, horizontal = 8.dp)
            .testTag(MONTHLY_CHART_SUMMARY_TAG)
            .clearAndSetSemantics {
                contentDescription = "$title. $subtitle"
            },
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun MonthlyBarColumn(
    week: MonthlyBarWeek,
    modifier: Modifier = Modifier,
    expanded: Boolean = false
) {
    val total = week.totalMillis
    val valueText = if (total != null) {
        formatCompactUsageDurationMillis(total)
    } else {
        stringResource(R.string.weekly_chart_no_data_short)
    }

    val spokenRange = if (week.firstDayOfMonth == week.lastDayOfMonth) {
        stringResource(R.string.monthly_chart_spoken_single_day, week.firstDayOfMonth)
    } else {
        stringResource(
            R.string.monthly_chart_spoken_days_range,
            week.firstDayOfMonth,
            week.lastDayOfMonth
        )
    }

    val barDescription = when {
        total != null && week.isCurrentWeek -> stringResource(
            R.string.monthly_chart_bar_description_current,
            week.weekNumber,
            spokenRange,
            formatSpokenUsageDurationMillis(total)
        )

        total != null -> stringResource(
            R.string.monthly_chart_bar_description_value,
            week.weekNumber,
            spokenRange,
            formatSpokenUsageDurationMillis(total)
        )

        week.isCurrentWeek -> stringResource(
            R.string.monthly_chart_bar_description_current_no_data,
            week.weekNumber,
            spokenRange
        )

        else -> stringResource(
            R.string.monthly_chart_bar_description_no_data,
            week.weekNumber,
            spokenRange
        )
    }

    val rangeLabel = if (week.firstDayOfMonth == week.lastDayOfMonth) {
        week.firstDayOfMonth.toString()
    } else {
        stringResource(R.string.monthly_chart_days_range, week.firstDayOfMonth, week.lastDayOfMonth)
    }

    val barColor = if (week.isCurrentWeek) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.secondary
    }
    val zeroBarColor = MaterialTheme.colorScheme.outline
    val noDataStrokeColor = MaterialTheme.colorScheme.outlineVariant

    if (expanded) {
        Column(
            modifier = modifier
                .testTag(monthlyBarTestTag(week.weekNumber))
                .clearAndSetSemantics { contentDescription = barDescription }
        ) {
            Text(barDescription, style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.height(6.dp))
            when {
                total == null -> NoDataBarPlaceholder(
                    strokeColor = noDataStrokeColor,
                    modifier = Modifier.width(24.dp).height(MONTHLY_NO_DATA_BOX_HEIGHT)
                )
                total == 0L -> Box(
                    Modifier.width(3.dp).height(12.dp).background(zeroBarColor)
                )
                else -> Box(Modifier.fillMaxWidth().height(12.dp)) {
                    Box(
                        Modifier.fillMaxWidth(week.barFraction.coerceIn(0f, 1f))
                            .height(12.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(barColor)
                    )
                }
            }
        }
        return
    }

    Column(
        modifier = modifier
            .testTag(monthlyBarTestTag(week.weekNumber))
            .clearAndSetSemantics {
                contentDescription = barDescription
            },
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = valueText,
            style = MaterialTheme.typography.labelSmall,
            color = if (week.hasData) {
                MaterialTheme.colorScheme.onSurface
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )

        Spacer(Modifier.height(6.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(MONTHLY_BAR_MAX_HEIGHT),
            contentAlignment = Alignment.BottomCenter
        ) {
            when {
                total == null -> {
                    NoDataBarPlaceholder(
                        strokeColor = noDataStrokeColor,
                        modifier = Modifier
                            .width(24.dp)
                            .height(MONTHLY_NO_DATA_BOX_HEIGHT)
                    )
                }

                total == 0L -> {
                    Box(
                        modifier = Modifier
                            .width(24.dp)
                            .height(MONTHLY_BAR_ZERO_HEIGHT)
                            .clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp))
                            .background(zeroBarColor)
                    )
                }

                else -> {
                    val computedHeight = (MONTHLY_BAR_MAX_HEIGHT * week.barFraction.coerceIn(0f, 1f))
                        .coerceAtLeast(MONTHLY_BAR_MIN_NON_ZERO_HEIGHT)
                    Box(
                        modifier = Modifier
                            .width(24.dp)
                            .height(computedHeight)
                            .clip(RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp))
                            .background(barColor)
                    )
                }
            }
        }

        Spacer(Modifier.height(8.dp))

        Text(
            text = stringResource(R.string.monthly_chart_week_short, week.weekNumber),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (week.isCurrentWeek) FontWeight.Bold else FontWeight.Normal,
            color = if (week.isCurrentWeek) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
            maxLines = 1
        )

        Text(
            text = rangeLabel,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MonthlyChartLegend() {
    FlowRow(
        modifier = Modifier
            .fillMaxWidth()
            .clearAndSetSemantics {},
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        LegendChip(
            color = MaterialTheme.colorScheme.primary,
            label = stringResource(R.string.monthly_chart_legend_current)
        )
        LegendChip(
            color = MaterialTheme.colorScheme.secondary,
            label = stringResource(R.string.weekly_chart_legend_recorded)
        )
        Text(
            text = stringResource(R.string.weekly_chart_legend_no_data),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

private const val PREVIEW_MILLIS_PER_MINUTE = 60_000L

private fun previewDecemberDayStart(day: Int, utc: TimeZone): Long =
    Calendar.getInstance(utc).apply {
        set(2026, Calendar.DECEMBER, day, 0, 0, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis

@Preview(showBackground = true)
@Composable
private fun MonthlyBarChartPopulatedPreview() {
    val utc = TimeZone.getTimeZone("UTC")
    // Dec 1 to Dec 15 archived, except Dec 9 (no data). Now: Wed Dec 16 at noon.
    val archived = (1..15)
        .filterNot { it == 9 }
        .map { day ->
            DailyUsage(
                dayStartMillis = previewDecemberDayStart(day, utc),
                totalMillis = (60 + day * 7L) * PREVIEW_MILLIS_PER_MINUTE
            )
        }
    val previewData = MonthlyChartDataBuilder.build(
        archivedDays = archived,
        todayLiveMillis = 95 * PREVIEW_MILLIS_PER_MINUTE,
        nowMillis = previewDecemberDayStart(16, utc) + 12 * 60 * PREVIEW_MILLIS_PER_MINUTE,
        timeZone = utc
    )

    StopScrollingTheme {
        MonthlyBarChart(
            data = previewData,
            modifier = Modifier.padding(16.dp)
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun MonthlyBarChartNoDataPreview() {
    val utc = TimeZone.getTimeZone("UTC")
    val emptyData = MonthlyChartDataBuilder.build(
        archivedDays = emptyList(),
        todayLiveMillis = null,
        nowMillis = previewDecemberDayStart(2, utc) + 8 * 60 * PREVIEW_MILLIS_PER_MINUTE,
        timeZone = utc
    )

    StopScrollingTheme {
        MonthlyBarChart(
            data = emptyData,
            modifier = Modifier.padding(16.dp)
        )
    }
}
