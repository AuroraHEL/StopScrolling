package com.example.stopscrolling.usage

import com.example.stopscrolling.data.DailyUsage
import java.util.Calendar
import java.util.TimeZone

/**
 * One bar of the monthly screen time chart (US-29): one calendar week of the month.
 *
 * Weeks run from Monday to Sunday (same convention as US-13 and the weekly chart).
 * The first and the last week of a month are often partial: a month that starts on a
 * Sunday has a first week of one day. [startMillis] and [endMillisExclusive] are cut to
 * the month, so they never go outside of it.
 *
 * [totalMillis] is null when no day of the week has data (nothing archived, or the week is
 * still in the future). It is 0L only when real 0-minute days were recorded.
 */
data class MonthlyBarWeek(
    /** Position of the week in the month, starting at 1. */
    val weekNumber: Int,
    /** First day of this week inside the month (00:00 local time). */
    val startMillis: Long,
    /** Start of the day after the last day of this week inside the month. */
    val endMillisExclusive: Long,
    /** Day of the month (1-31) of the first day of this week. */
    val firstDayOfMonth: Int,
    /** Day of the month (1-31) of the last day of this week. */
    val lastDayOfMonth: Int,
    val totalMillis: Long?,
    val recordedDaysCount: Int,
    val isCurrentWeek: Boolean,
    val isFuture: Boolean,
    val barFraction: Float
) {
    val hasData: Boolean
        get() = totalMillis != null
}

/** Complete monthly chart model ready for rendering in [com.example.stopscrolling.ui.statistics.MonthlyBarChart]. */
data class MonthlyChartData(
    val monthStartMillis: Long,
    val weeks: List<MonthlyBarWeek>,
    val totalRecordedMillis: Long,
    val recordedDaysCount: Int,
    val maxWeekMillis: Long
) {
    val hasAnyData: Boolean
        get() = recordedDaysCount > 0
}

/**
 * Pure builder that groups the days of the current month into Monday-to-Sunday weeks (US-29).
 *
 * Per day, the rule is the same as in [WeeklyChartDataBuilder]:
 *  - today uses the live value of US-27 (today is not archived yet),
 *  - a future day has no data,
 *  - a past day uses its archived [DailyUsage] row, or has no data if there is none.
 *
 * The total of a week is the sum of its days that have data. A day without data is never
 * counted as 0.
 */
object MonthlyChartDataBuilder {

    fun build(
        archivedDays: List<DailyUsage>,
        todayLiveMillis: Long?,
        nowMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): MonthlyChartData {
        val monthStart = MonthBoundary.startOfMonthMillis(nowMillis, timeZone)
        val nextMonthStart = MonthBoundary.startOfNextMonthMillis(nowMillis, timeZone)
        val todayStart = DayBoundary.startOfDayMillis(nowMillis, timeZone)
        val archivedByDayStart = archivedDays.associateBy { it.dayStartMillis }

        val buckets = mutableListOf<WeekBucket>()
        val calendar = Calendar.getInstance(timeZone).apply { timeInMillis = monthStart }

        while (calendar.timeInMillis < nextMonthStart) {
            val dayStart = calendar.timeInMillis
            val dayOfMonth = calendar.get(Calendar.DAY_OF_MONTH)
            val weekStart = WeekBoundary.startOfWeekMillis(dayStart, timeZone)

            if (buckets.isEmpty() || buckets.last().weekStartMillis != weekStart) {
                buckets.add(WeekBucket(weekStartMillis = weekStart, firstDayStart = dayStart, firstDayOfMonth = dayOfMonth))
            }

            val dayTotal: Long? = when {
                dayStart == todayStart -> todayLiveMillis?.coerceAtLeast(0L)
                dayStart > todayStart -> null
                else -> archivedByDayStart[dayStart]?.totalMillis?.coerceAtLeast(0L)
            }
            buckets.last().addDay(dayOfMonth, dayTotal)

            // We add one calendar day, not 24 hours (a day can have 23 or 25 hours with DST).
            calendar.add(Calendar.DAY_OF_MONTH, 1)
        }

        val rawWeeks = buckets.mapIndexed { index, bucket ->
            val endExclusive = if (index + 1 < buckets.size) buckets[index + 1].firstDayStart else nextMonthStart
            RawWeek(
                bucket = bucket,
                weekNumber = index + 1,
                endMillisExclusive = endExclusive,
                totalMillis = if (bucket.recordedDays > 0) bucket.sumMillis else null
            )
        }

        val maxWeekMillis = rawWeeks.mapNotNull { it.totalMillis }.maxOrNull() ?: 0L

        val weeks = rawWeeks.map { raw ->
            val total = raw.totalMillis
            val barFraction = if (total == null || total <= 0L || maxWeekMillis <= 0L) {
                0f
            } else {
                (total.toFloat() / maxWeekMillis.toFloat()).coerceIn(0f, 1f)
            }
            MonthlyBarWeek(
                weekNumber = raw.weekNumber,
                startMillis = raw.bucket.firstDayStart,
                endMillisExclusive = raw.endMillisExclusive,
                firstDayOfMonth = raw.bucket.firstDayOfMonth,
                lastDayOfMonth = raw.bucket.lastDayOfMonth,
                totalMillis = total,
                recordedDaysCount = raw.bucket.recordedDays,
                isCurrentWeek = todayStart >= raw.bucket.firstDayStart && todayStart < raw.endMillisExclusive,
                isFuture = raw.bucket.firstDayStart > todayStart,
                barFraction = barFraction
            )
        }

        return MonthlyChartData(
            monthStartMillis = monthStart,
            weeks = weeks,
            totalRecordedMillis = weeks.sumOf { it.totalMillis ?: 0L },
            recordedDaysCount = weeks.sumOf { it.recordedDaysCount },
            maxWeekMillis = maxWeekMillis
        )
    }

    /* Days of one calendar week that belong to the month, collected while we walk the month. */
    private class WeekBucket(
        val weekStartMillis: Long,
        val firstDayStart: Long,
        val firstDayOfMonth: Int
    ) {
        var lastDayOfMonth: Int = firstDayOfMonth
            private set
        var sumMillis: Long = 0L
            private set
        var recordedDays: Int = 0
            private set

        fun addDay(dayOfMonth: Int, totalMillis: Long?) {
            lastDayOfMonth = dayOfMonth
            if (totalMillis != null) {
                sumMillis += totalMillis
                recordedDays++
            }
        }
    }

    private class RawWeek(
        val bucket: WeekBucket,
        val weekNumber: Int,
        val endMillisExclusive: Long,
        val totalMillis: Long?
    )
}
