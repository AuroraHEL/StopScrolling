package com.example.stopscrolling.usage

import com.example.stopscrolling.data.DailyUsage
import java.util.Calendar
import java.util.TimeZone

/** Monday-to-Sunday day slots matching US-13 and US-29 week conventions. */
enum class WeekdaySlot(val index: Int) {
    MONDAY(0),
    TUESDAY(1),
    WEDNESDAY(2),
    THURSDAY(3),
    FRIDAY(4),
    SATURDAY(5),
    SUNDAY(6)
}

/**
 * Single day entry in the weekly screen time chart (US-29).
 *
 * [totalMillis] is null when no data exists for that day (missing archive or future day),
 * and 0L only when a real 0-minute total was recorded.
 */
data class WeeklyBarDay(
    val weekday: WeekdaySlot,
    val dayStartMillis: Long,
    val totalMillis: Long?,
    val isToday: Boolean,
    val isFuture: Boolean,
    val barFraction: Float
) {
    val hasData: Boolean
        get() = totalMillis != null
}

/** Complete 7-day chart model ready for rendering in [com.example.stopscrolling.ui.statistics.WeeklyBarChart]. */
data class WeeklyChartData(
    val weekStartMillis: Long,
    val days: List<WeeklyBarDay>,
    val totalRecordedMillis: Long,
    val recordedDaysCount: Int,
    val maxDayMillis: Long
) {
    val hasAnyData: Boolean
        get() = recordedDaysCount > 0
}

/**
 * Pure builder that combines archived Room [DailyUsage] rows with today's live US-27 total
 * into a 7-day Monday-to-Sunday [WeeklyChartData] model (US-29).
 */
object WeeklyChartDataBuilder {

    fun build(
        archivedDays: List<DailyUsage>,
        todayLiveMillis: Long?,
        nowMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): WeeklyChartData {
        val weekStart = WeekBoundary.startOfWeekMillis(nowMillis, timeZone)
        val todayStart = DayBoundary.startOfDayMillis(nowMillis, timeZone)
        val archivedByDayStart = archivedDays.associateBy { it.dayStartMillis }

        val calendar = Calendar.getInstance(timeZone).apply {
            timeInMillis = weekStart
        }

        val rawDays = WeekdaySlot.entries.map { slot ->
            val slotStart = calendar.timeInMillis
            val isToday = slotStart == todayStart
            val isFuture = slotStart > todayStart

            val totalMillis: Long? = when {
                isToday -> todayLiveMillis?.coerceAtLeast(0L)
                isFuture -> null
                else -> archivedByDayStart[slotStart]?.totalMillis?.coerceAtLeast(0L)
            }

            // Advance by 1 calendar day so DST 23-hour and 25-hour days stay at 00:00.
            calendar.add(Calendar.DAY_OF_YEAR, 1)

            Triple(slot, slotStart, totalMillis to (isToday to isFuture))
        }

        val maxDayMillis = rawDays
            .mapNotNull { it.third.first }
            .maxOrNull() ?: 0L

        val days = rawDays.map { (slot, slotStart, valueAndFlags) ->
            val totalMillis = valueAndFlags.first
            val (isToday, isFuture) = valueAndFlags.second
            val barFraction = if (totalMillis == null || totalMillis <= 0L || maxDayMillis <= 0L) {
                0f
            } else {
                (totalMillis.toFloat() / maxDayMillis.toFloat()).coerceIn(0f, 1f)
            }

            WeeklyBarDay(
                weekday = slot,
                dayStartMillis = slotStart,
                totalMillis = totalMillis,
                isToday = isToday,
                isFuture = isFuture,
                barFraction = barFraction
            )
        }

        val recordedDays = days.mapNotNull { it.totalMillis }
        return WeeklyChartData(
            weekStartMillis = weekStart,
            days = days,
            totalRecordedMillis = recordedDays.sum(),
            recordedDaysCount = recordedDays.size,
            maxDayMillis = maxDayMillis
        )
    }
}