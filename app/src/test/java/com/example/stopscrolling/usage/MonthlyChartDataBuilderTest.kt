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
 * Tests of the grouping of the days of a month into Monday-to-Sunday weeks (US-29).
 * They cover the boundaries: months that start in the middle of a week, the Monday reset,
 * the first day of the month, and the clock change.
 */
class MonthlyChartDataBuilderTest {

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

    private fun usage(year: Int, month: Int, day: Int, minutes: Long): DailyUsage =
        DailyUsage(dayStart(year, month, day), minutes(minutes))

    // First and last day of the month of each week, for example [1 to 1, 2 to 8, ...].
    private fun ranges(data: MonthlyChartData): List<Pair<Int, Int>> =
        data.weeks.map { it.firstDayOfMonth to it.lastDayOfMonth }

    // ---------- Months that start in the middle of a week ----------

    @Test
    fun monthStartingOnSunday_firstWeekHasOnlyOneDay() {
        // November 2026 starts on a Sunday and ends on a Monday.
        val data = MonthlyChartDataBuilder.build(
            archivedDays = emptyList(),
            todayLiveMillis = null,
            nowMillis = timeOf(2026, Calendar.NOVEMBER, 18, 12),
            timeZone = zone
        )

        assertEquals(
            listOf(1 to 1, 2 to 8, 9 to 15, 16 to 22, 23 to 29, 30 to 30),
            ranges(data)
        )
        assertEquals((1..6).toList(), data.weeks.map { it.weekNumber })
        assertEquals(dayStart(2026, Calendar.NOVEMBER, 1), data.monthStartMillis)
    }

    @Test
    fun monthStartingOnTuesday_firstAndLastWeeksArePartial() {
        // December 2026 starts on a Tuesday and ends on a Thursday.
        val data = MonthlyChartDataBuilder.build(
            archivedDays = emptyList(),
            todayLiveMillis = null,
            nowMillis = timeOf(2026, Calendar.DECEMBER, 2, 12),
            timeZone = zone
        )

        assertEquals(
            listOf(1 to 6, 7 to 13, 14 to 20, 21 to 27, 28 to 31),
            ranges(data)
        )
    }

    @Test
    fun monthStartingOnMonday_hasOnlyFullWeeks() {
        // February 2027 starts on a Monday and has exactly 28 days.
        val data = MonthlyChartDataBuilder.build(
            archivedDays = emptyList(),
            todayLiveMillis = null,
            nowMillis = timeOf(2027, Calendar.FEBRUARY, 10, 12),
            timeZone = zone
        )

        assertEquals(listOf(1 to 7, 8 to 14, 15 to 21, 22 to 28), ranges(data))
    }

    @Test
    fun leapFebruary_lastWeekHasTheTwoLastDays() {
        // February 2028 starts on a Tuesday and has 29 days.
        val data = MonthlyChartDataBuilder.build(
            archivedDays = emptyList(),
            todayLiveMillis = null,
            nowMillis = timeOf(2028, Calendar.FEBRUARY, 29, 9),
            timeZone = zone
        )

        assertEquals(
            listOf(1 to 6, 7 to 13, 14 to 20, 21 to 27, 28 to 29),
            ranges(data)
        )
        assertEquals(
            dayStart(2028, Calendar.MARCH, 1),
            data.weeks.last().endMillisExclusive
        )
    }

    @Test
    fun weeks_coverTheWholeMonthWithoutGapOrOverlap() {
        val months = listOf(
            2026 to Calendar.JANUARY,
            2026 to Calendar.MARCH, // clocks go forward
            2026 to Calendar.OCTOBER, // clocks go back
            2026 to Calendar.NOVEMBER,
            2026 to Calendar.DECEMBER, // next month is in the next year
            2028 to Calendar.FEBRUARY // leap year
        )

        for ((year, month) in months) {
            val data = MonthlyChartDataBuilder.build(
                archivedDays = emptyList(),
                todayLiveMillis = null,
                nowMillis = timeOf(year, month, 15, 12),
                timeZone = zone
            )

            val weeks = data.weeks
            assertEquals(MonthBoundary.startOfMonthMillis(timeOf(year, month, 15), zone), weeks.first().startMillis)
            assertEquals(MonthBoundary.startOfNextMonthMillis(timeOf(year, month, 15), zone), weeks.last().endMillisExclusive)
            for (i in 0 until weeks.size - 1) {
                assertEquals(weeks[i].endMillisExclusive, weeks[i + 1].startMillis)
            }

            val daysInMonth = Calendar.getInstance(zone).apply {
                set(year, month, 1)
            }.getActualMaximum(Calendar.DAY_OF_MONTH)
            assertEquals(daysInMonth, weeks.sumOf { it.lastDayOfMonth - it.firstDayOfMonth + 1 })
            assertEquals(1, weeks.first().firstDayOfMonth)
            assertEquals(daysInMonth, weeks.last().lastDayOfMonth)
        }
    }

    // ---------- Totals and no-data ----------

    @Test
    fun weekTotal_sumsOnlyTheDaysThatHaveData() {
        // Week 1 of December 2026 is Tue 1 to Sun 6. Now: Wed Dec 16.
        val data = MonthlyChartDataBuilder.build(
            archivedDays = listOf(
                usage(2026, Calendar.DECEMBER, 1, 30),
                usage(2026, Calendar.DECEMBER, 2, 40),
                usage(2026, Calendar.DECEMBER, 3, 0) // a real 0 minutes
            ),
            todayLiveMillis = null,
            nowMillis = timeOf(2026, Calendar.DECEMBER, 16, 12),
            timeZone = zone
        )

        val week1 = data.weeks[0]
        assertEquals(minutes(70), week1.totalMillis)
        // Dec 4, 5 and 6 have no row: they are not counted as 0-minute days.
        assertEquals(3, week1.recordedDaysCount)
        assertEquals(minutes(70), data.totalRecordedMillis)
        assertEquals(3, data.recordedDaysCount)
    }

    @Test
    fun weekWithoutAnyData_isNullAndNotZero() {
        val data = MonthlyChartDataBuilder.build(
            archivedDays = listOf(usage(2026, Calendar.DECEMBER, 1, 30)),
            todayLiveMillis = null,
            nowMillis = timeOf(2026, Calendar.DECEMBER, 16, 12),
            timeZone = zone
        )

        val week2 = data.weeks[1] // Dec 7 to 13: past week, nothing archived
        assertNull(week2.totalMillis)
        assertFalse(week2.hasData)
        assertEquals(0, week2.recordedDaysCount)
        assertEquals(0f, week2.barFraction, 0.0001f)
        assertFalse(week2.isFuture)
    }

    @Test
    fun weekWithOnlyRealZeroDays_isZeroAndHasData() {
        val data = MonthlyChartDataBuilder.build(
            archivedDays = listOf(usage(2026, Calendar.DECEMBER, 8, 0)),
            todayLiveMillis = null,
            nowMillis = timeOf(2026, Calendar.DECEMBER, 16, 12),
            timeZone = zone
        )

        val week2 = data.weeks[1]
        assertEquals(0L, week2.totalMillis)
        assertTrue(week2.hasData)
        assertEquals(1, week2.recordedDaysCount)
    }

    @Test
    fun emptyMonth_hasNoData() {
        val data = MonthlyChartDataBuilder.build(
            archivedDays = emptyList(),
            todayLiveMillis = null,
            nowMillis = timeOf(2026, Calendar.DECEMBER, 2, 12),
            timeZone = zone
        )

        assertFalse(data.hasAnyData)
        assertEquals(0, data.recordedDaysCount)
        assertEquals(0L, data.totalRecordedMillis)
        assertEquals(0L, data.maxWeekMillis)
        assertTrue(data.weeks.all { it.totalMillis == null })
    }

    @Test
    fun negativeArchivedValue_isCountedAsZero() {
        val data = MonthlyChartDataBuilder.build(
            archivedDays = listOf(DailyUsage(dayStart(2026, Calendar.DECEMBER, 2), -5L)),
            todayLiveMillis = null,
            nowMillis = timeOf(2026, Calendar.DECEMBER, 16, 12),
            timeZone = zone
        )

        assertEquals(0L, data.weeks[0].totalMillis)
    }

    // ---------- Today and the future ----------

    @Test
    fun today_usesTheLiveValueAndIgnoresItsArchiveRow() {
        // Wed Dec 9 is in week 2 (Dec 7 to 13).
        val data = MonthlyChartDataBuilder.build(
            archivedDays = listOf(
                usage(2026, Calendar.DECEMBER, 8, 20),
                usage(2026, Calendar.DECEMBER, 9, 5) // should not be used: today is live
            ),
            todayLiveMillis = minutes(45),
            nowMillis = timeOf(2026, Calendar.DECEMBER, 9, 14),
            timeZone = zone
        )

        assertEquals(minutes(65), data.weeks[1].totalMillis)
        assertEquals(2, data.weeks[1].recordedDaysCount)
    }

    @Test
    fun today_withoutLiveValue_isNotCounted() {
        val data = MonthlyChartDataBuilder.build(
            archivedDays = listOf(usage(2026, Calendar.DECEMBER, 8, 20)),
            todayLiveMillis = null,
            nowMillis = timeOf(2026, Calendar.DECEMBER, 9, 14),
            timeZone = zone
        )

        assertEquals(minutes(20), data.weeks[1].totalMillis)
        assertEquals(1, data.weeks[1].recordedDaysCount)
    }

    @Test
    fun futureWeeks_haveNoDataAndAreFlagged() {
        val data = MonthlyChartDataBuilder.build(
            archivedDays = listOf(usage(2026, Calendar.DECEMBER, 8, 20)),
            todayLiveMillis = minutes(10),
            nowMillis = timeOf(2026, Calendar.DECEMBER, 9, 14),
            timeZone = zone
        )

        // Weeks 3, 4 and 5 are after today.
        for (i in 2..4) {
            assertNull(data.weeks[i].totalMillis)
            assertTrue(data.weeks[i].isFuture)
            assertFalse(data.weeks[i].isCurrentWeek)
        }
        assertFalse(data.weeks[0].isFuture)
        assertFalse(data.weeks[0].isCurrentWeek)
        assertTrue(data.weeks[1].isCurrentWeek)
        assertFalse(data.weeks[1].isFuture)
    }

    @Test
    fun futureDaysOfTheCurrentWeek_areNotCountedEvenIfARowExists() {
        // A row for a day after today should never exist, but it must not change the chart.
        val data = MonthlyChartDataBuilder.build(
            archivedDays = listOf(usage(2026, Calendar.DECEMBER, 11, 99)),
            todayLiveMillis = minutes(10),
            nowMillis = timeOf(2026, Calendar.DECEMBER, 9, 14),
            timeZone = zone
        )

        assertEquals(minutes(10), data.weeks[1].totalMillis)
    }

    // ---------- Monday reset and first day of the month ----------

    @Test
    fun mondayAtMidnight_startsANewWeek_andTheSundayStaysInThePreviousWeek() {
        // Mon Dec 14 at 00:00:00. Sunday Dec 13 belongs to week 2, Monday Dec 14 starts week 3.
        val data = MonthlyChartDataBuilder.build(
            archivedDays = listOf(usage(2026, Calendar.DECEMBER, 13, 100)),
            todayLiveMillis = minutes(2),
            nowMillis = timeOf(2026, Calendar.DECEMBER, 14, 0, 0, 0),
            timeZone = zone
        )

        assertEquals(minutes(100), data.weeks[1].totalMillis)
        assertFalse(data.weeks[1].isCurrentWeek)

        assertEquals(minutes(2), data.weeks[2].totalMillis)
        assertTrue(data.weeks[2].isCurrentWeek)
        assertEquals(dayStart(2026, Calendar.DECEMBER, 14), data.weeks[2].startMillis)
    }

    @Test
    fun sundayLastSecond_isStillInThePreviousWeek() {
        // Sun Dec 13 at 23:59:59: week 2 is still the current week and week 3 is the future.
        val data = MonthlyChartDataBuilder.build(
            archivedDays = emptyList(),
            todayLiveMillis = minutes(7),
            nowMillis = timeOf(2026, Calendar.DECEMBER, 13, 23, 59, 59),
            timeZone = zone
        )

        assertTrue(data.weeks[1].isCurrentWeek)
        assertEquals(minutes(7), data.weeks[1].totalMillis)
        assertTrue(data.weeks[2].isFuture)
        assertNull(data.weeks[2].totalMillis)
    }

    @Test
    fun firstOfMonthAtMidnight_ignoresTheLastDaysOfThePreviousMonth() {
        // Tue Dec 1 at 00:00:00. Mon Nov 30 is in the same calendar week but not in December.
        val data = MonthlyChartDataBuilder.build(
            archivedDays = listOf(usage(2026, Calendar.NOVEMBER, 30, 80)),
            todayLiveMillis = minutes(3),
            nowMillis = timeOf(2026, Calendar.DECEMBER, 1, 0, 0, 0),
            timeZone = zone
        )

        assertEquals(dayStart(2026, Calendar.DECEMBER, 1), data.weeks[0].startMillis)
        assertEquals(minutes(3), data.weeks[0].totalMillis)
        assertEquals(1, data.weeks[0].recordedDaysCount)
        assertEquals(minutes(3), data.totalRecordedMillis)
        assertTrue(data.weeks[0].isCurrentWeek)
    }

    @Test
    fun lastDayOfMonth_isInTheLastWeek() {
        // Thu Dec 31, 23:59:59. The last week (28 to 31) is the current one.
        val data = MonthlyChartDataBuilder.build(
            archivedDays = listOf(usage(2026, Calendar.DECEMBER, 28, 10)),
            todayLiveMillis = minutes(4),
            nowMillis = timeOf(2026, Calendar.DECEMBER, 31, 23, 59, 59),
            timeZone = zone
        )

        val last = data.weeks.last()
        assertTrue(last.isCurrentWeek)
        assertEquals(minutes(14), last.totalMillis)
        assertEquals(dayStart(2027, Calendar.JANUARY, 1), last.endMillisExclusive)
    }

    // ---------- Bar heights ----------

    @Test
    fun barFraction_isRelativeToTheBiggestWeek() {
        val data = MonthlyChartDataBuilder.build(
            archivedDays = listOf(
                usage(2026, Calendar.DECEMBER, 2, 100), // week 1: 100
                usage(2026, Calendar.DECEMBER, 8, 50), // week 2: 50
                usage(2026, Calendar.DECEMBER, 15, 0) // week 3: real 0
            ),
            todayLiveMillis = null,
            nowMillis = timeOf(2026, Calendar.DECEMBER, 16, 12),
            timeZone = zone
        )

        assertEquals(minutes(100), data.maxWeekMillis)
        assertEquals(1.0f, data.weeks[0].barFraction, 0.0001f)
        assertEquals(0.5f, data.weeks[1].barFraction, 0.0001f)
        assertEquals(0f, data.weeks[2].barFraction, 0.0001f)
        assertEquals(minutes(150), data.totalRecordedMillis)
    }

    // ---------- Clock change ----------

    @Test
    fun monthWithClockChange_keepsEveryWeekAtLocalMidnight() {
        // October 2026: the clocks go back on Sunday Oct 25 (a day of 25 hours).
        val data = MonthlyChartDataBuilder.build(
            archivedDays = listOf(
                usage(2026, Calendar.OCTOBER, 24, 30),
                usage(2026, Calendar.OCTOBER, 25, 50)
            ),
            todayLiveMillis = minutes(5),
            nowMillis = timeOf(2026, Calendar.OCTOBER, 28, 10),
            timeZone = zone
        )

        assertEquals(
            listOf(1 to 4, 5 to 11, 12 to 18, 19 to 25, 26 to 31),
            ranges(data)
        )
        assertEquals(minutes(80), data.weeks[3].totalMillis)
        assertEquals(dayStart(2026, Calendar.OCTOBER, 26), data.weeks[4].startMillis)
        assertEquals(minutes(5), data.weeks[4].totalMillis)
        assertTrue(data.weeks[4].isCurrentWeek)
    }
}
