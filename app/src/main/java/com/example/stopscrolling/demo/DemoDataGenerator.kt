package com.example.stopscrolling.demo

import com.example.stopscrolling.data.DailyUsage
import com.example.stopscrolling.data.LimitType
import com.example.stopscrolling.usage.DayBoundary
import java.util.TimeZone

/** A sample group for the demo. The first apps of [candidatePackages] that are installed are used. */
data class DemoGroup(
    val name: String,
    val candidatePackages: List<String>,
    val timeLimitMinutes: Int,
    val limitType: LimitType,
    val weeklyLimitMinutes: Int = 0
)

/**
 * Sample data for the live demo (PC-06). It has no Android class, and it is always the same:
 * there is nothing random, so the demo looks the same every time.
 *
 * The story of the data: the user used the phone a lot, and the habit gets better. The usage
 * of the regulated apps goes down, and the last [EXPECTED_STREAK] days are under 10 minutes,
 * so the dashboard shows a streak of [EXPECTED_STREAK] days. The day before them is a bad day
 * (38 minutes), so the streak stops there, as the real rules say.
 *
 * One day has no data (the phone was off), to show the "no data" state of the charts.
 *
 * Today is not part of the data: it is not finished, and the charts use the live value.
 */
object DemoDataGenerator {

    /** Number of finished days that are filled, starting with yesterday. */
    const val HISTORY_DAYS = 35

    /** The streak that the dashboard shows with this data. */
    const val EXPECTED_STREAK = 5

    /** The day (1 = yesterday) that has no data, so that the "no data" state is visible. */
    const val DAYS_AGO_WITHOUT_DATA = 8

    // Total phone usage in minutes, for 1 day ago (yesterday), 2 days ago, ... 35 days ago
    private val TOTAL_MINUTES = intArrayOf(
        105, 98, 112, 90, 101, 135, 150,
        160, 172, 158, 181, 190, 176, 165,
        188, 201, 195, 210, 218, 205, 192,
        220, 231, 226, 240, 235, 228, 245,
        250, 238, 241, 255, 247, 260, 252
    )

    // Usage of the regulated apps in minutes, for the same days
    private val REGULATED_MINUTES = intArrayOf(
        4, 7, 3, 9, 2, 38, 52,
        61, 55, 70, 48, 66, 72, 58,
        75, 80, 68, 90, 85, 78, 92,
        95, 88, 100, 97, 105, 99, 102,
        110, 104, 98, 115, 108, 112, 106
    )

    /** The sample groups. A group is created only if one of its apps is installed. */
    val groups: List<DemoGroup> = listOf(
        DemoGroup(
            name = "Social Media",
            candidatePackages = listOf(
                "com.instagram.android",
                "com.zhiliaoapp.musically",
                "com.snapchat.android",
                "com.facebook.katana",
                "com.twitter.android",
                "com.reddit.frontpage",
                "com.whatsapp"
            ),
            timeLimitMinutes = 30,
            limitType = LimitType.HARD,
            weeklyLimitMinutes = 150
        ),
        DemoGroup(
            name = "Video & Streaming",
            candidatePackages = listOf(
                "com.google.android.youtube",
                "com.netflix.mediaclient",
                "tv.twitch.android.app",
                "com.amazon.avod.thirdpartyclient",
                "com.disney.disneyplus"
            ),
            timeLimitMinutes = 60,
            limitType = LimitType.SOFT
        )
    )

    /** The name of the group that uses any installed apps when no sample app is installed. */
    const val FALLBACK_GROUP_NAME = "Demo apps"

    /**
     * The finished days to save, from yesterday back to [HISTORY_DAYS] days ago.
     * Each day starts at local midnight, as the days that the app archives itself.
     * The day [DAYS_AGO_WITHOUT_DATA] is left out.
     */
    fun dailyUsage(
        nowMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): List<DailyUsage> {
        val days = mutableListOf<DailyUsage>()
        var dayStart = DayBoundary.startOfDayMillis(nowMillis, timeZone)

        for (daysAgo in 1..HISTORY_DAYS) {
            // One calendar day back, not 24 hours: a day has 23 or 25 hours when the clocks change
            dayStart = DayBoundary.startOfPreviousDayMillis(dayStart, timeZone)

            if (daysAgo == DAYS_AGO_WITHOUT_DATA) continue

            days.add(
                DailyUsage(
                    dayStartMillis = dayStart,
                    totalMillis = TOTAL_MINUTES[daysAgo - 1] * MILLIS_PER_MINUTE,
                    regulatedMillis = REGULATED_MINUTES[daysAgo - 1] * MILLIS_PER_MINUTE
                )
            )
        }

        return days
    }

    private const val MILLIS_PER_MINUTE = 60_000L
}
