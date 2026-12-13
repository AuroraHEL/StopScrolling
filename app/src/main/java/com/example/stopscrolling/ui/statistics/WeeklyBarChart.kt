package com.example.stopscrolling.ui.statistics

import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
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
import com.example.stopscrolling.ui.overlay.formatDuration
import com.example.stopscrolling.ui.theme.StopScrollingTheme
import com.example.stopscrolling.usage.WeeklyBarDay
import com.example.stopscrolling.usage.WeeklyChartData
import com.example.stopscrolling.usage.WeeklyChartDataBuilder
import com.example.stopscrolling.usage.WeekdaySlot
import java.util.Calendar
import java.util.TimeZone

private const val MILLIS_PER_MINUTE = 60_000L
private val BAR_MAX_HEIGHT = 140.dp
private val BAR_MIN_NON_ZERO_HEIGHT = 8.dp
private val BAR_ZERO_HEIGHT = 3.dp
private val NO_DATA_BOX_HEIGHT = 24.dp

internal const val WEEKLY_CHART_SUMMARY_TAG = "weekly_chart_summary"
internal fun weeklyBarTestTag(weekday: WeekdaySlot): String = "weekly_bar_${weekday.index}"

/**
 * Reusable 7-day Monday-to-Sunday bar chart component for the Statistics screen (US-29).
 *
 * Displays today's live usage alongside archived days, distinguishes 'no data' days from
 * real 0-minute days, and provides a screen-reader summary plus per-bar content descriptions.
 */
@Composable
fun WeeklyBarChart(
    data: WeeklyChartData,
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
                text = stringResource(R.string.weekly_chart_title),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.semantics { heading() }
            )

            Spacer(Modifier.height(4.dp))

            if (!data.hasAnyData) {
                WeeklyChartNoDataState()
            } else {
                WeeklyChartSummary(
                    totalRecordedMillis = data.totalRecordedMillis,
                    recordedDaysCount = data.recordedDaysCount
                )

                Spacer(Modifier.height(16.dp))

                BoxWithConstraints(Modifier.fillMaxWidth()) {
                    val largeText = LocalDensity.current.fontScale >= 1.5f
                    if (largeText || maxWidth < 280.dp) {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            data.days.forEach { day ->
                                WeeklyBarColumn(day = day, modifier = Modifier.fillMaxWidth(), expanded = true)
                            }
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.Bottom
                        ) {
                            data.days.forEach { day ->
                                WeeklyBarColumn(day = day, modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))

                WeeklyChartLegend()
            }
        }
    }
}

@Composable
private fun WeeklyChartSummary(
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
        R.string.weekly_chart_summary_description,
        totalSpoken,
        daysLabel
    )

    Text(
        text = stringResource(R.string.weekly_chart_summary_visible, totalSpoken, daysLabel),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier
            .testTag(WEEKLY_CHART_SUMMARY_TAG)
            .clearAndSetSemantics {
                contentDescription = summaryDescription
            }
    )
}

@Composable
private fun WeeklyChartNoDataState() {
    val title = stringResource(R.string.weekly_chart_no_data_title)
    val subtitle = stringResource(R.string.weekly_chart_no_data_subtitle)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 24.dp, horizontal = 8.dp)
            .testTag(WEEKLY_CHART_SUMMARY_TAG)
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
private fun WeeklyBarColumn(
    day: WeeklyBarDay,
    modifier: Modifier = Modifier,
    expanded: Boolean = false
) {
    val shortLabel = weekdayShortLabel(day.weekday)
    val fullLabel = weekdayFullLabel(day.weekday)
    val valueText = if (day.totalMillis != null) {
        formatCompactUsageDurationMillis(day.totalMillis)
    } else {
        stringResource(R.string.weekly_chart_no_data_short)
    }

    val barDescription = when {
        day.totalMillis != null && day.isToday -> stringResource(
            R.string.weekly_chart_bar_description_today,
            fullLabel,
            formatSpokenUsageDurationMillis(day.totalMillis)
        )

        day.totalMillis != null -> stringResource(
            R.string.weekly_chart_bar_description_value,
            fullLabel,
            formatSpokenUsageDurationMillis(day.totalMillis)
        )

        day.isToday -> stringResource(
            R.string.weekly_chart_bar_description_today_no_data,
            fullLabel
        )

        else -> stringResource(
            R.string.weekly_chart_bar_description_no_data,
            fullLabel
        )
    }

    val barColor = if (day.isToday) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.secondary
    }
    val zeroBarColor = MaterialTheme.colorScheme.outline
    val noDataStrokeColor = MaterialTheme.colorScheme.outlineVariant

    if (expanded) {
        Column(
            modifier = modifier
                .testTag(weeklyBarTestTag(day.weekday))
                .clearAndSetSemantics { contentDescription = barDescription }
        ) {
            Text(barDescription, style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.height(6.dp))
            when {
                day.totalMillis == null -> NoDataBarPlaceholder(
                    strokeColor = noDataStrokeColor,
                    modifier = Modifier.width(24.dp).height(NO_DATA_BOX_HEIGHT)
                )
                day.totalMillis == 0L -> Box(
                    Modifier.width(3.dp).height(12.dp).background(zeroBarColor)
                )
                else -> Box(Modifier.fillMaxWidth().height(12.dp)) {
                    Box(
                        Modifier.fillMaxWidth(day.barFraction.coerceIn(0f, 1f))
                            .height(12.dp).clip(RoundedCornerShape(4.dp)).background(barColor)
                    )
                }
            }
        }
        return
    }

    Column(
        modifier = modifier
            .testTag(weeklyBarTestTag(day.weekday))
            .clearAndSetSemantics {
                contentDescription = barDescription
            },
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = valueText,
            style = MaterialTheme.typography.labelSmall,
            color = if (day.hasData) {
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
                .height(BAR_MAX_HEIGHT),
            contentAlignment = Alignment.BottomCenter
        ) {
            when {
                day.totalMillis == null -> {
                    NoDataBarPlaceholder(
                        strokeColor = noDataStrokeColor,
                        modifier = Modifier
                            .width(24.dp)
                            .height(NO_DATA_BOX_HEIGHT)
                    )
                }

                day.totalMillis == 0L -> {
                    Box(
                        modifier = Modifier
                            .width(24.dp)
                            .height(BAR_ZERO_HEIGHT)
                            .clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp))
                            .background(zeroBarColor)
                    )
                }

                else -> {
                    val computedHeight = (BAR_MAX_HEIGHT * day.barFraction.coerceIn(0f, 1f))
                        .coerceAtLeast(BAR_MIN_NON_ZERO_HEIGHT)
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
            text = shortLabel,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (day.isToday) FontWeight.Bold else FontWeight.Normal,
            color = if (day.isToday) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
            maxLines = 1
        )
    }
}

@Composable
internal fun NoDataBarPlaceholder(
    strokeColor: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val strokeWidthPx = 1.5.dp.toPx()
        val dashLengthPx = 4.dp.toPx()
        val gapLengthPx = 3.dp.toPx()
        val cornerPx = 4.dp.toPx()
        drawRoundRect(
            color = strokeColor,
            cornerRadius = CornerRadius(cornerPx, cornerPx),
            style = Stroke(
                width = strokeWidthPx,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(dashLengthPx, gapLengthPx), 0f)
            )
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WeeklyChartLegend() {
    FlowRow(
        modifier = Modifier
            .fillMaxWidth()
            .clearAndSetSemantics {},
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        LegendChip(
            color = MaterialTheme.colorScheme.primary,
            label = stringResource(R.string.weekly_chart_legend_today)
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

@Composable
internal fun LegendChip(
    color: Color,
    label: String
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(color)
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun weekdayShortLabel(slot: WeekdaySlot): String = when (slot) {
    WeekdaySlot.MONDAY -> stringResource(R.string.weekday_short_mon)
    WeekdaySlot.TUESDAY -> stringResource(R.string.weekday_short_tue)
    WeekdaySlot.WEDNESDAY -> stringResource(R.string.weekday_short_wed)
    WeekdaySlot.THURSDAY -> stringResource(R.string.weekday_short_thu)
    WeekdaySlot.FRIDAY -> stringResource(R.string.weekday_short_fri)
    WeekdaySlot.SATURDAY -> stringResource(R.string.weekday_short_sat)
    WeekdaySlot.SUNDAY -> stringResource(R.string.weekday_short_sun)
}

@Composable
private fun weekdayFullLabel(slot: WeekdaySlot): String = when (slot) {
    WeekdaySlot.MONDAY -> stringResource(R.string.weekday_full_mon)
    WeekdaySlot.TUESDAY -> stringResource(R.string.weekday_full_tue)
    WeekdaySlot.WEDNESDAY -> stringResource(R.string.weekday_full_wed)
    WeekdaySlot.THURSDAY -> stringResource(R.string.weekday_full_thu)
    WeekdaySlot.FRIDAY -> stringResource(R.string.weekday_full_fri)
    WeekdaySlot.SATURDAY -> stringResource(R.string.weekday_full_sat)
    WeekdaySlot.SUNDAY -> stringResource(R.string.weekday_full_sun)
}

@Composable
internal fun formatSpokenUsageDurationMillis(durationMillis: Long): String {
    if (durationMillis in 1L until MILLIS_PER_MINUTE) {
        return stringResource(R.string.duration_less_than_minute)
    }
    val totalMinutes = (durationMillis.coerceAtLeast(0L) / MILLIS_PER_MINUTE).toInt()
    return formatDuration(totalMinutes)
}

@Composable
internal fun formatCompactUsageDurationMillis(durationMillis: Long): String {
    if (durationMillis in 1L until MILLIS_PER_MINUTE) {
        return stringResource(R.string.weekly_chart_duration_less_than_minute_short)
    }
    val totalMinutes = (durationMillis.coerceAtLeast(0L) / MILLIS_PER_MINUTE).toInt()
    val hours = totalMinutes / 60
    val minutes = totalMinutes % 60
    return when {
        hours == 0 -> stringResource(R.string.weekly_chart_duration_minutes_short, minutes)
        minutes == 0 -> stringResource(R.string.weekly_chart_duration_hours_short, hours)
        else -> stringResource(R.string.weekly_chart_duration_hours_minutes_short, hours, minutes)
    }
}

@Preview(showBackground = true)
@Composable
private fun WeeklyBarChartPopulatedPreview() {
    val utc = TimeZone.getTimeZone("UTC")
    fun dayStart(month: Int, day: Int): Long = Calendar.getInstance(utc).apply {
        set(2026, month, day, 0, 0, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    val wednesdayNoon = dayStart(Calendar.DECEMBER, 2) + 12 * 60 * MILLIS_PER_MINUTE
    val previewData = WeeklyChartDataBuilder.build(
        archivedDays = listOf(
            DailyUsage(dayStart(Calendar.NOVEMBER, 30), 95 * MILLIS_PER_MINUTE), // Mon
            DailyUsage(dayStart(Calendar.DECEMBER, 1), 0L) // Tue: real 0 min
        ),
        todayLiveMillis = 135 * MILLIS_PER_MINUTE, // Wed live
        nowMillis = wednesdayNoon,
        timeZone = utc
    )

    StopScrollingTheme {
        WeeklyBarChart(
            data = previewData,
            modifier = Modifier.padding(16.dp)
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun WeeklyBarChartNoDataPreview() {
    val utc = TimeZone.getTimeZone("UTC")
    val mondayMorning = Calendar.getInstance(utc).apply {
        set(2026, Calendar.NOVEMBER, 30, 8, 0, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    val emptyData = WeeklyChartDataBuilder.build(
        archivedDays = emptyList(),
        todayLiveMillis = null,
        nowMillis = mondayMorning,
        timeZone = utc
    )

    StopScrollingTheme {
        WeeklyBarChart(
            data = emptyData,
            modifier = Modifier.padding(16.dp)
        )
    }
}
