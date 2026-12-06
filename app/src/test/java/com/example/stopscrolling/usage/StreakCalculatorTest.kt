package com.example.stopscrolling.usage

import com.example.stopscrolling.data.DailyUsage
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

/** US-31: rules of the daily streak. */
class StreakCalculatorTest {

    private val zone = TimeZone.getTimeZone("Europe/Helsinki")
    private val minute = 60_000L

    private fun timeOf(year: Int, month: Int, day: Int, hour: Int = 0, minute: Int = 0): Long {
        return Calendar.getInstance(zone).apply {
            set(year, month, day, hour, minute, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    // The test "now" is 26 November 2026, 10:00. Yesterday is the 25th.
    private val now = timeOf(2026, Calendar.NOVEMBER, 26, 10, 0)

    /** A finished day of November 2026 with its regulated usage (null = unknown). */
    private fun nov(day: Int, regulatedMinutes: Long?): DailyUsage = DailyUsage(
        dayStartMillis = timeOf(2026, Calendar.NOVEMBER, day),
        totalMillis = 120 * minute,
        regulatedMillis = regulatedMinutes?.let { it * minute }
    )

    private fun streak(vararg days: DailyUsage, at: Long = now): Int =
        StreakCalculator.currentStreak(days.toList(), at, zone)

    @Test
    fun withoutAnyArchivedDay_streakIsZero() {
        assertEquals(0, streak())
    }

    @Test
    fun yesterdayUnderTheLimit_streakIsOne() {
        assertEquals(1, streak(nov(25, 4)))
    }

    @Test
    fun severalConsecutiveDaysUnderTheLimit_areCounted() {
        assertEquals(3, streak(nov(25, 3), nov(24, 0), nov(23, 9)))
    }

    @Test
    fun zeroMinutesCountsForTheStreak() {
        assertEquals(1, streak(nov(25, 0)))
    }

    @Test
    fun exactlyTheLimitDoesNotCount_butJustUnderDoes() {
        assertEquals(0, streak(nov(25, 10)))
        assertEquals(
            1,
            streak(
                DailyUsage(
                    dayStartMillis = timeOf(2026, Calendar.NOVEMBER, 25),
                    totalMillis = 0L,
                    regulatedMillis = 10 * minute - 1
                )
            )
        )
    }

    @Test
    fun yesterdayOverTheLimit_streakIsZeroEvenIfOlderDaysWereGood() {
        assertEquals(0, streak(nov(25, 45), nov(24, 2), nov(23, 2)))
    }

    @Test
    fun aDayOverTheLimit_stopsTheStreakAtThatDay() {
        assertEquals(1, streak(nov(25, 2), nov(24, 30), nov(23, 2), nov(22, 2)))
    }

    @Test
    fun todayIsInProgress_andIsNeverCounted() {
        // A row for today should not exist, but if it does it must not count
        assertEquals(1, streak(nov(26, 0), nov(25, 5)))
        assertEquals(0, streak(nov(26, 0)))
    }

    @Test
    fun aMissingDay_breaksTheStreak() {
        // The 24th is missing (the phone was off all day)
        assertEquals(1, streak(nov(25, 1), nov(23, 1), nov(22, 1)))
    }

    @Test
    fun yesterdayMissing_streakIsZero() {
        assertEquals(0, streak(nov(24, 1), nov(23, 1)))
    }

    @Test
    fun anUnknownRegulatedTotal_breaksTheStreak() {
        // The 24th was archived before US-31 or when there was no group: null, not 0 minutes
        assertEquals(1, streak(nov(25, 1), nov(24, null), nov(23, 1)))
        assertEquals(0, streak(nov(25, null), nov(24, 1)))
    }

    @Test
    fun theOrderOfTheArchivedDaysDoesNotMatter() {
        assertEquals(3, streak(nov(23, 1), nov(25, 1), nov(24, 1)))
    }

    @Test
    fun afterMidnight_yesterdayBecomesTheNewDayToCheck() {
        // On the 27th at 00:05 the 26th is finished and the streak grows
        val after = timeOf(2026, Calendar.NOVEMBER, 27, 0, 5)
        assertEquals(2, streak(nov(26, 1), nov(25, 1), at = after))
        // The same data one day before gives only 1
        assertEquals(1, streak(nov(25, 1), at = now))
    }

    @Test
    fun aCustomLimitIsUsed() {
        val days = listOf(nov(25, 20), nov(24, 20))
        assertEquals(0, StreakCalculator.currentStreak(days, now, zone))
        assertEquals(2, StreakCalculator.currentStreak(days, now, zone, limitMillis = 30 * minute))
    }

    @Test
    fun streakContinuesAcrossTheAutumnClockChange() {
        // Finland goes back one hour on 25 October 2026: that day has 25 hours
        val today = timeOf(2026, Calendar.OCTOBER, 27, 12, 0)
        val days = (24..26).map { day ->
            DailyUsage(
                dayStartMillis = timeOf(2026, Calendar.OCTOBER, day),
                totalMillis = 0L,
                regulatedMillis = 5 * minute
            )
        }
        assertEquals(3, StreakCalculator.currentStreak(days, today, zone))
    }

    @Test
    fun streakContinuesAcrossTheSpringClockChange() {
        // Finland goes forward one hour on 29 March 2026: that day has 23 hours
        val today = timeOf(2026, Calendar.MARCH, 31, 12, 0)
        val days = (28..30).map { day ->
            DailyUsage(
                dayStartMillis = timeOf(2026, Calendar.MARCH, day),
                totalMillis = 0L,
                regulatedMillis = 5 * minute
            )
        }
        assertEquals(3, StreakCalculator.currentStreak(days, today, zone))
    }
}
