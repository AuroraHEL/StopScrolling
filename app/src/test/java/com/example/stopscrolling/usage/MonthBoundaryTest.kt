package com.example.stopscrolling.usage

import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class MonthBoundaryTest {

    private val zone = TimeZone.getTimeZone("Europe/Helsinki")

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

    @Test
    fun startOfMonth_returnsFirstDayAtMidnight() {
        val midMonth = timeOf(2026, Calendar.NOVEMBER, 18, 14, 30, 15)

        val start = MonthBoundary.startOfMonthMillis(midMonth, zone)

        assertEquals(timeOf(2026, Calendar.NOVEMBER, 1), start)
    }

    @Test
    fun startOfNextMonth_fromDecember_rollsOverToJanuaryNextYear() {
        val december = timeOf(2026, Calendar.DECEMBER, 31, 23, 59, 59)

        val next = MonthBoundary.startOfNextMonthMillis(december, zone)

        assertEquals(timeOf(2027, Calendar.JANUARY, 1), next)
    }

    @Test
    fun startOfNextMonth_handlesLeapYearFebruary() {
        val febLeap = timeOf(2028, Calendar.FEBRUARY, 29, 12, 0, 0)

        val next = MonthBoundary.startOfNextMonthMillis(febLeap, zone)

        assertEquals(timeOf(2028, Calendar.MARCH, 1), next)
    }

    @Test
    fun startOfNextMonth_acrossDstTransition_staysAtMidnight() {
        // October 2026 in Europe/Helsinki includes the fall-back clock change.
        val october = timeOf(2026, Calendar.OCTOBER, 28, 10, 0, 0)

        val start = MonthBoundary.startOfMonthMillis(october, zone)
        val next = MonthBoundary.startOfNextMonthMillis(october, zone)

        assertEquals(timeOf(2026, Calendar.OCTOBER, 1), start)
        assertEquals(timeOf(2026, Calendar.NOVEMBER, 1), next)
    }
}