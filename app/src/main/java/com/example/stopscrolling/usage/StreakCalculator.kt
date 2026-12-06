package com.example.stopscrolling.usage

import com.example.stopscrolling.data.DailyUsage
import java.util.TimeZone

/**
 * US-31: computes the daily streak. It does not use Android classes, so it is easy to test.
 *
 * A day counts for the streak when the regulated apps (the apps that are in a group)
 * were used for LESS than [STREAK_LIMIT_MILLIS] that day.
 * The streak is the number of consecutive finished days that count, starting from yesterday.
 *
 * - Today is "in progress": it is never counted. It is evaluated when it is archived at midnight.
 * - A day that is missing (the phone was off all day) or whose regulated total is unknown (NULL)
 *   breaks the streak. It is not the same as 0 minutes.
 */
object StreakCalculator {

    /** A day counts when the regulated usage is under 10 minutes (to confirm at Sprint Planning). */
    const val STREAK_LIMIT_MILLIS = 10 * 60_000L

    /**
     * Returns the current streak, in days, at the moment [nowMillis].
     * [days] are the archived days, in any order.
     */
    fun currentStreak(
        days: List<DailyUsage>,
        nowMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault(),
        limitMillis: Long = STREAK_LIMIT_MILLIS
    ): Int {
        val regulatedByDay: Map<Long, Long?> =
            days.associate { it.dayStartMillis to it.regulatedMillis }

        var streak = 0
        // We start with yesterday: today is not finished yet
        var dayStart = DayBoundary.startOfPreviousDayMillis(nowMillis, timeZone)

        // There cannot be more counted days than archived days, so this loop always ends
        while (streak < days.size) {
            val regulatedMillis = regulatedByDay[dayStart] ?: break
            if (regulatedMillis >= limitMillis) break

            streak++
            dayStart = DayBoundary.startOfPreviousDayMillis(dayStart, timeZone)
        }

        return streak
    }
}
