package com.example.stopscrolling.usage

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build


private const val LOOKBACK_MILLIS = 6 * 60 * 60 * 1000L

/**
 * Reads today's phone usage via [UsageTracker] while excluding StopScrolling
 * and installed home launcher packages (US-27 and US-28).
 *
 * Call these functions from a background thread (e.g., Dispatchers.IO) to avoid ANRs.
 */
class DailyUsageProvider(
    context: Context,
    private val usageTracker: UsageTracker = UsageTracker(context)
) {

    private val appContext = context.applicationContext

    /**
     * Returns StopScrolling's own package name plus all installed home launcher packages.
     */
    fun getExcludedPackages(): Set<String> {
        val excluded = mutableSetOf(appContext.packageName)
        val homeIntent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_HOME)
        }
        val packageManager = appContext.packageManager
        val homeActivities = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            packageManager.queryIntentActivities(
                homeIntent,
                PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_ALL.toLong())
            )
        } else {
            @Suppress("DEPRECATION")
            packageManager.queryIntentActivities(homeIntent, PackageManager.MATCH_ALL)
        }

        for (resolveInfo in homeActivities) {
            resolveInfo.activityInfo?.packageName?.let { excluded.add(it) }
        }
        return excluded
    }

    /**
     * Returns today's foreground duration (in milliseconds) per non-excluded app.
     * Reused by US-28 so per-app totals match the dashboard daily total.
     */
    fun getTodayFilteredUsagePerPackage(
        nowMillis: Long = System.currentTimeMillis()
    ): Map<String, Long> {
        val rawUsage = usageTracker.getTodayUsagePerPackage(nowMillis)
        return DailyUsageAggregator.filterExcludedPackages(rawUsage, getExcludedPackages())
    }

    /**
     * Returns today's total phone usage time across all non-excluded apps, in milliseconds.
     */
    fun getTodayTotalUsageMillis(
        nowMillis: Long = System.currentTimeMillis()
    ): Long {
        val rawUsage = usageTracker.getTodayUsagePerPackage(nowMillis)
        return DailyUsageAggregator.computeTotalUsageMillis(rawUsage, getExcludedPackages())
    }

    /**
     * Returns total phone usage time (in milliseconds) across all non-excluded apps
     * between [startMillis] and [endMillis]. Used by US-27 to archive a finished day at midnight.
     */
    fun getTotalUsageMillisForRange(
        startMillis: Long,
        endMillis: Long
    ): Long {
        if (endMillis <= startMillis) return 0L
        val events = usageTracker.readForegroundEvents(startMillis - LOOKBACK_MILLIS, endMillis)
        val rawUsage = UsageCalculator.sumForegroundTime(events, startMillis, endMillis)
        return DailyUsageAggregator.computeTotalUsageMillis(rawUsage, getExcludedPackages())
    }

    /**
     * Returns the usage time (in milliseconds) of the [regulatedPackages] only (the apps that
     * are in a group) between [startMillis] and [endMillis]. Used by US-31 to archive the
     * regulated total of a finished day, which decides if the day counts for the streak.
     */
    fun getRegulatedUsageMillisForRange(
        startMillis: Long,
        endMillis: Long,
        regulatedPackages: Set<String>
    ): Long {
        if (endMillis <= startMillis || regulatedPackages.isEmpty()) return 0L
        val events = usageTracker.readForegroundEvents(startMillis - LOOKBACK_MILLIS, endMillis)
        val rawUsage = UsageCalculator.sumForegroundTime(events, startMillis, endMillis)
        return DailyUsageAggregator.computeRegulatedUsageMillis(
            usagePerPackage = rawUsage,
            regulatedPackages = regulatedPackages,
            excludedPackages = getExcludedPackages()
        )
    }
}