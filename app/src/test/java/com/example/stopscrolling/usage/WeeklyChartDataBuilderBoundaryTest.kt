package com.example.stopscrolling.usage

import com.example.stopscrolling.data.DailyUsage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

/*
 * Boundary tests of the weekly chart (US-29): the Monday reset and the weeks that
 * go over two months or two years. The other cases are in [WeeklyChartDataBuilderTest].
 */
class WeeklyChartDataBuilderBoundaryTest {

    private val zone = TimeZone.getTimeZone("Europe/Helsinki")

    private fun dayStart(year: Int, month: Int, day: Int): Long {
        return Calendar.getInstance(zone).apply {
            set(year, month, day, 0, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    private fun timeOf(
        year: Int,
        month: Int,
        day: Int,
        hour: Int = 0,
        minute: Int = 0,
        second: Int = 0
    ): Long {
        return Calendar.getInstance(zone).apply {
            set(year, month, day, hour, minute, second)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    private fun minutes(value: Long): Long = value * 60_000L

    @Test
    fun mondayAtMidnight_startsANewWeek_andTheSundayIsNotInTheChart() {
        // Mon Dec 7 at 00:00:00. The week of Sun Dec 6 is finished.
        val data = WeeklyChartDataBuilder.build(
            archivedDays = listOf(DailyUsage(dayStart(2026, Calendar.DECEMBER, 6), minutes(90))),
            todayLiveMillis = minutes(1),
            nowMillis = timeOf(2026, Calendar.DECEMBER, 7, 0, 0, 0),
            timeZone = zone
        )

        assertEquals(dayStart(2026, Calendar.DECEMBER, 7), data.weekStartMillis)
        assertTrue(data.days[0].isToday)
        assertEquals(minutes(1), data.days[0].totalMillis)
        assertEquals(1, data.recordedDaysCount)
        assertEquals(minutes(1), data.totalRecordedMillis)
        assertTrue(data.days.drop(1).all { it.totalMillis == null })
    }

    @Test
    fun sundayLastSecond_isStillTheLastDayOfTheWeek() {
        // Sun Dec 6 at 23:59:59 belongs to the week of Mon Nov 30.
        val data = WeeklyChartDataBuilder.build(
            archivedDays = listOf(
                DailyUsage(dayStart(2026, Calendar.NOVEMBER, 30), minutes(60)),
                DailyUsage(dayStart(2026, Calendar.DECEMBER, 5), minutes(30))
            ),
            todayLiveMillis = minutes(15),
            nowMillis = timeOf(2026, Calendar.DECEMBER, 6, 23, 59, 59),
            timeZone = zone
        )

        assertEquals(dayStart(2026, Calendar.NOVEMBER, 30), data.weekStartMillis)
        assertTrue(data.days[6].isToday)
        assertEquals(minutes(15), data.days[6].totalMillis)
        assertEquals(minutes(60), data.days[0].totalMillis)
        assertEquals(minutes(30), data.days[5].totalMillis)
        assertFalse(data.days.any { it.isFuture })
        assertEquals(3, data.recordedDaysCount)
    }

    @Test
    fun weekOverTwoMonths_listsTheSevenConsecutiveDays() {
        // Mon Nov 30 to Sun Dec 6, 2026.
        val data = WeeklyChartDataBuilder.build(
            archivedDays = emptyList(),
            todayLiveMillis = null,
            nowMillis = timeOf(2026, Calendar.DECEMBER, 2, 12),
            timeZone = zone
        )

        val expected = listOf(
            dayStart(2026, Calendar.NOVEMBER, 30),
            dayStart(2026, Calendar.DECEMBER, 1),
            dayStart(2026, Calendar.DECEMBER, 2),
            dayStart(2026, Calendar.DECEMBER, 3),
            dayStart(2026, Calendar.DECEMBER, 4),
            dayStart(2026, Calendar.DECEMBER, 5),
            dayStart(2026, Calendar.DECEMBER, 6)
        )
        assertEquals(expected, data.days.map { it.dayStartMillis })
    }

    @Test
    fun weekOverTwoYears_listsTheSevenConsecutiveDays() {
        // Mon Dec 28, 2026 to Sun Jan 3, 2027. Now: Fri Jan 1, 2027.
        val data = WeeklyChartDataBuilder.build(
            archivedDays = listOf(DailyUsage(dayStart(2026, Calendar.DECEMBER, 31), minutes(25))),
            todayLiveMillis = minutes(5),
            nowMillis = timeOf(2027, Calendar.JANUARY, 1, 12),
            timeZone = zone
        )

        assertEquals(dayStart(2026, Calendar.DECEMBER, 28), data.days.first().dayStartMillis)
        assertEquals(dayStart(2027, Calendar.JANUARY, 3), data.days.last().dayStartMillis)
        assertEquals(minutes(25), data.days[3].totalMillis) // Thu Dec 31
        assertTrue(data.days[4].isToday) // Fri Jan 1
        assertEquals(minutes(5), data.days[4].totalMillis)
        assertNull(data.days[5].totalMillis)
        assertTrue(data.days[5].isFuture)
    }
}
