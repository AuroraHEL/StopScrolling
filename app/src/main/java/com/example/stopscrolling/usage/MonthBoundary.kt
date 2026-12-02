package com.example.stopscrolling.usage

import java.util.Calendar
import java.util.TimeZone

/*
 * Helper to find where "this month" starts and ends (US-29).
 *
 * A month runs from the 1st at 00:00:00.000 to the 1st of the next month
 * at 00:00:00.000 (exclusive) in the local time zone.
 */
object MonthBoundary {

    /*
     * Returns the start of the month (1st day at 00:00:00.000) that contains [nowMillis],
     * in milliseconds since the epoch.
     */
    fun startOfMonthMillis(
        nowMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): Long {
        val calendar = Calendar.getInstance(timeZone)
        calendar.timeInMillis = nowMillis
        calendar.set(Calendar.DAY_OF_MONTH, 1)
        calendar.set(Calendar.HOUR_OF_DAY, 0)
        calendar.set(Calendar.MINUTE, 0)
        calendar.set(Calendar.SECOND, 0)
        calendar.set(Calendar.MILLISECOND, 0)
        return calendar.timeInMillis
    }

    /*
     * Returns the start of the next month (1st day of next month at 00:00:00.000),
     * in milliseconds since the epoch. Handles 28/29/30/31-day months, year rollovers,
     * and daylight saving transitions using calendar arithmetic.
     */
    fun startOfNextMonthMillis(
        nowMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): Long {
        val calendar = Calendar.getInstance(timeZone)
        calendar.timeInMillis = startOfMonthMillis(nowMillis, timeZone)
        calendar.add(Calendar.MONTH, 1)
        calendar.set(Calendar.HOUR_OF_DAY, 0)
        calendar.set(Calendar.MINUTE, 0)
        calendar.set(Calendar.SECOND, 0)
        calendar.set(Calendar.MILLISECOND, 0)
        return calendar.timeInMillis
    }
}