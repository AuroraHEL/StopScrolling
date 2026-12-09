package com.example.stopscrolling.demo

import com.example.stopscrolling.data.DailyUsage
import com.example.stopscrolling.data.LimitType
import com.example.stopscrolling.usage.DayBoundary
import com.example.stopscrolling.usage.MonthlyChartDataBuilder
import com.example.stopscrolling.usage.StreakCalculator
import com.example.stopscrolling.usage.WeeklyChartDataBuilder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

/** PC-06: the sample data of the demo is always the same, and it follows the real rules. */
class DemoDataGeneratorTest {

    private val helsinki = TimeZone.getTimeZone("Europe/Helsinki")
    private val minute = 60_000L

    private fun timeOf(
        zone: TimeZone,
        year: Int,
        month: Int,
        day: Int,
        hour: Int = 10,
        minute: Int = 0
    ): Long = Calendar.getInstance(zone).apply {
        set(year, month, day, hour, minute, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    // The day of the presentation: Thursday 10 December 2026
    private val presentationDay = timeOf(helsinki, 2026, Calendar.DECEMBER, 10)

    private fun days(now: Long = presentationDay, zone: TimeZone = helsinki) =
        DemoDataGenerator.dailyUsage(now, zone)

    // ---------- Shape of the data ----------

    @Test
    fun hasOneDayForEachFinishedDay_exceptTheDayWithoutData() {
        val rows = days()

        assertEquals(DemoDataGenerator.HISTORY_DAYS - 1, rows.size)
        assertEquals(rows.size, rows.map { it.dayStartMillis }.distinct().size)
    }

    @Test
    fun startsYesterday_andNeverContainsToday() {
        val now = presentationDay
        val rows = days(now)
        val todayStart = DayBoundary.startOfDayMillis(now, helsinki)
        val yesterdayStart = DayBoundary.startOfPreviousDayMillis(now, helsinki)

        assertTrue(rows.none { it.dayStartMillis >= todayStart })
        assertEquals(yesterdayStart, rows.maxOf { it.dayStartMillis })
    }

    @Test
    fun theDayWithoutData_isMissing() {
        val now = presentationDay
        var missingDay = DayBoundary.startOfDayMillis(now, helsinki)
        repeat(DemoDataGenerator.DAYS_AGO_WITHOUT_DATA) {
            missingDay = DayBoundary.startOfPreviousDayMillis(missingDay, helsinki)
        }

        assertTrue(days(now).none { it.dayStartMillis == missingDay })
        // The days around it are there
        assertTrue(
            days(now).any {
                it.dayStartMillis == DayBoundary.startOfNextDayMillis(missingDay, helsinki)
            }
        )
        assertTrue(
            days(now).any {
                it.dayStartMillis == DayBoundary.startOfPreviousDayMillis(missingDay, helsinki)
            }
        )
    }

    @Test
    fun everyDayStartsAtLocalMidnight() {
        for (row in days()) {
            val calendar = Calendar.getInstance(helsinki).apply { timeInMillis = row.dayStartMillis }

            assertEquals(0, calendar.get(Calendar.HOUR_OF_DAY))
            assertEquals(0, calendar.get(Calendar.MINUTE))
            assertEquals(0, calendar.get(Calendar.SECOND))
            assertEquals(0, calendar.get(Calendar.MILLISECOND))
        }
    }

    @Test
    fun theValuesAreRealistic_regulatedUsageIsPartOfTheTotal() {
        for (row in days()) {
            val regulated = row.regulatedMillis

            assertTrue("The regulated total is saved, not unknown", regulated != null)
            assertTrue(regulated!! > 0L)
            assertTrue(regulated <= row.totalMillis)
            // Less than 8 hours in a day
            assertTrue(row.totalMillis < 8 * 60 * minute)
        }
    }

    // ---------- Always the same ----------

    @Test
    fun theSameDayGivesExactlyTheSameData() {
        assertEquals(days(), days())
    }

    @Test
    fun theHourOfTheDayDoesNotChangeTheData() {
        val morning = timeOf(helsinki, 2026, Calendar.DECEMBER, 10, 0, 1)
        val night = timeOf(helsinki, 2026, Calendar.DECEMBER, 10, 23, 59)

        assertEquals(days(morning), days(night))
    }

    @Test
    fun theNextDayShiftsTheWholeHistoryByOneDay() {
        val today = days(presentationDay)
        val tomorrow = days(presentationDay + 24 * 60 * minute)

        // Same values, one day later
        assertEquals(today.map { it.totalMillis }, tomorrow.map { it.totalMillis })
        assertNotEquals(today.map { it.dayStartMillis }, tomorrow.map { it.dayStartMillis })
    }

    // ---------- It follows the rules of the app ----------

    @Test
    fun theDashboardShowsTheExpectedStreak() {
        val streak = StreakCalculator.currentStreak(days(), presentationDay, helsinki)

        assertEquals(DemoDataGenerator.EXPECTED_STREAK, streak)
    }

    @Test
    fun theStreakStopsAtTheBadDay_andNotBefore() {
        val rows = days()
        val limit = StreakCalculator.STREAK_LIMIT_MILLIS
        var dayStart = DayBoundary.startOfDayMillis(presentationDay, helsinki)
        val regulatedByDaysAgo = (1..DemoDataGenerator.EXPECTED_STREAK + 1).map {
            dayStart = DayBoundary.startOfPreviousDayMillis(dayStart, helsinki)
            rows.first { row -> row.dayStartMillis == dayStart }.regulatedMillis!!
        }

        // The last days are under the limit, the next one is over it
        assertTrue(regulatedByDaysAgo.take(DemoDataGenerator.EXPECTED_STREAK).all { it < limit })
        assertTrue(regulatedByDaysAgo[DemoDataGenerator.EXPECTED_STREAK] >= limit)
    }

    @Test
    fun theStreakIsTheSameInEveryTimeZone_andAcrossClockChanges() {
        val zones = listOf("UTC", "Europe/Helsinki", "America/New_York", "Asia/Tokyo", "Asia/Kathmandu")
        // Include the days when the clocks change in Finland (29 March and 25 October 2026)
        val moments = listOf(
            listOf(2026, Calendar.MARCH, 30),
            listOf(2026, Calendar.MARCH, 31),
            listOf(2026, Calendar.OCTOBER, 26),
            listOf(2026, Calendar.OCTOBER, 27),
            listOf(2026, Calendar.DECEMBER, 10)
        )

        for (zoneId in zones) {
            val zone = TimeZone.getTimeZone(zoneId)
            for ((year, month, day) in moments) {
                val now = timeOf(zone, year, month, day)
                val streak = StreakCalculator.currentStreak(days(now, zone), now, zone)

                assertEquals("$zoneId $year-$month-$day", DemoDataGenerator.EXPECTED_STREAK, streak)
            }
        }
    }

    @Test
    fun theWeeklyChartHasTheDaysOfTheWeekBeforeToday() {
        // Thursday: Monday, Tuesday and Wednesday are finished
        val chart = WeeklyChartDataBuilder.build(
            archivedDays = days(),
            todayLiveMillis = 30 * minute,
            nowMillis = presentationDay,
            timeZone = helsinki
        )

        assertTrue(chart.hasAnyData)
        assertEquals(4, chart.recordedDaysCount) // 3 finished days and today
    }

    @Test
    fun theMonthlyChartShowsWeeksWithData_andTheDayWithoutData() {
        val chart = MonthlyChartDataBuilder.build(
            archivedDays = days(),
            todayLiveMillis = 30 * minute,
            nowMillis = presentationDay,
            timeZone = helsinki
        )

        assertTrue(chart.hasAnyData)
        // 1 to 9 December are finished, 2 December has no data (8 days before the 10th),
        // and today is counted with its live value: 8 finished days and today
        assertEquals(9, chart.recordedDaysCount)
        assertTrue(chart.weeks.first().hasData)
        assertTrue(chart.weeks.first().recordedDaysCount < 6)
    }

    // ---------- Groups ----------

    @Test
    fun sampleGroups_areUsableAndDifferent() {
        val groups = DemoDataGenerator.groups

        assertEquals(groups.size, groups.map { it.name }.distinct().size)
        for (group in groups) {
            assertTrue(group.name.isNotBlank())
            assertTrue(group.candidatePackages.isNotEmpty())
            assertEquals(group.candidatePackages.size, group.candidatePackages.distinct().size)
            assertTrue(group.timeLimitMinutes in 1..24 * 60)
            // The same rule as the app: the weekly limit is never lower than the daily one
            assertTrue(group.weeklyLimitMinutes == 0 || group.weeklyLimitMinutes >= group.timeLimitMinutes)
        }
    }

    @Test
    fun sampleGroups_showBothKindsOfLimit() {
        val types = DemoDataGenerator.groups.map { it.limitType }.toSet()

        assertTrue(LimitType.HARD in types)
        assertTrue(LimitType.SOFT in types)
    }

    @Test
    fun sampleGroups_doNotShareApps_andNoneIsOurApp() {
        val all = DemoDataGenerator.groups.flatMap { it.candidatePackages }

        assertEquals(all.size, all.distinct().size)
        assertFalse(all.any { it.startsWith("com.example.stopscrolling") })
    }

    @Test
    fun theFallbackGroupNameIsNotUsedByASampleGroup() {
        assertTrue(DemoDataGenerator.groups.none { it.name == DemoDataGenerator.FALLBACK_GROUP_NAME })
    }
}
