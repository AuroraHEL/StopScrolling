package com.example.stopscrolling.usage

import org.junit.Assert.assertEquals
import org.junit.Test

/** US-31: the usage of the regulated apps (the apps that are in a group). */
class DailyUsageAggregatorRegulatedTest {

    private val minute = 60_000L

    @Test
    fun regulatedUsage_sumsOnlyTheRegulatedApps() {
        val usage = mapOf(
            "com.instagram.android" to 4 * minute,
            "com.tiktok" to 3 * minute,
            "com.spotify.music" to 50 * minute
        )

        val result = DailyUsageAggregator.computeRegulatedUsageMillis(
            usagePerPackage = usage,
            regulatedPackages = setOf("com.instagram.android", "com.tiktok"),
            excludedPackages = emptySet()
        )

        assertEquals(7 * minute, result)
    }

    @Test
    fun regulatedUsage_withNoRegulatedApp_isZero() {
        val usage = mapOf("com.instagram.android" to 4 * minute)

        val result = DailyUsageAggregator.computeRegulatedUsageMillis(
            usagePerPackage = usage,
            regulatedPackages = emptySet(),
            excludedPackages = emptySet()
        )

        assertEquals(0L, result)
    }

    @Test
    fun regulatedUsage_ofAnAppThatWasNotUsed_isZero() {
        val usage = mapOf("com.spotify.music" to 10 * minute)

        val result = DailyUsageAggregator.computeRegulatedUsageMillis(
            usagePerPackage = usage,
            regulatedPackages = setOf("com.instagram.android"),
            excludedPackages = emptySet()
        )

        assertEquals(0L, result)
    }

    @Test
    fun regulatedUsage_ignoresExcludedPackagesAndNonPositiveValues() {
        val usage = mapOf(
            "com.instagram.android" to 2 * minute,
            "com.launcher" to 30 * minute,
            "com.tiktok" to 0L,
            "com.reddit" to -5 * minute
        )

        val result = DailyUsageAggregator.computeRegulatedUsageMillis(
            usagePerPackage = usage,
            regulatedPackages = setOf(
                "com.instagram.android",
                "com.launcher",
                "com.tiktok",
                "com.reddit"
            ),
            excludedPackages = setOf("com.launcher")
        )

        assertEquals(2 * minute, result)
    }

    @Test
    fun regulatedUsage_countsAnAppOnlyOnce_evenIfSeveralGroupsContainIt() {
        // The caller gives a Set, so an app that is in two groups is only one entry
        val regulated = listOf(
            listOf("com.instagram.android", "com.tiktok"),
            listOf("com.instagram.android")
        ).flatten().toSet()
        val usage = mapOf("com.instagram.android" to 6 * minute)

        val result = DailyUsageAggregator.computeRegulatedUsageMillis(
            usagePerPackage = usage,
            regulatedPackages = regulated,
            excludedPackages = emptySet()
        )

        assertEquals(6 * minute, result)
    }
}
