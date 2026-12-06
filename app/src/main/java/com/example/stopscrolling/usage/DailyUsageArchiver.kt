package com.example.stopscrolling.usage

import com.example.stopscrolling.data.DailyUsage
import com.example.stopscrolling.data.repository.DailyUsageRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.TimeZone

/**
 * Archives finished days' total phone usage into Room (US-27).
 *
 * Checks up to [maxBackfillDays] previous days (default 7, matching Android's UsageEvents
 * retention window) so multi-day downtime gaps are backfilled once the phone turns back on.
 * Already-archived days are skipped without re-querying UsageStatsManager.
 *
 * US-31: each day also stores the usage of the regulated apps, used by the daily streak.
 */
class DailyUsageArchiver(
    private val repository: DailyUsageRepository,
    private val hasPermission: () -> Boolean,
    private val computeRangeTotalMillis: (Long, Long) -> Long,
    // US-31: usage of the apps that are in a group. It returns null when it is unknown
    // (for example when there is no group yet), and then the day does not count for the streak.
    private val computeRangeRegulatedMillis: suspend (Long, Long) -> Long? = { _, _ -> null },
    private val maxBackfillDays: Int = DEFAULT_BACKFILL_DAYS,
    private val timeZoneProvider: () -> TimeZone = { TimeZone.getDefault() },
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) {

    /**
     * Archives any unarchived finished days within the last [maxBackfillDays] days.
     * Returns the number of newly saved day records.
     */
    suspend fun archiveMissingDaysIfNeeded(
        nowMillis: Long = System.currentTimeMillis()
    ): Int {
        if (!hasPermission() || maxBackfillDays <= 0) return 0

        val zone = timeZoneProvider()
        var rangeEnd = DayBoundary.startOfDayMillis(nowMillis, zone)
        var archivedCount = 0

        repeat(maxBackfillDays) {
            val rangeStart = DayBoundary.startOfPreviousDayMillis(rangeEnd, zone)
            if (repository.getByDayStart(rangeStart) == null) {
                val (totalMillis, regulatedMillis) = withContext(ioDispatcher) {
                    computeRangeTotalMillis(rangeStart, rangeEnd) to
                        computeRangeRegulatedMillis(rangeStart, rangeEnd)
                }

                repository.save(
                    DailyUsage(
                        dayStartMillis = rangeStart,
                        totalMillis = totalMillis.coerceAtLeast(0L),
                        regulatedMillis = regulatedMillis?.coerceAtLeast(0L)
                    )
                )
                archivedCount++
            }
            rangeEnd = rangeStart
        }

        return archivedCount
    }

    companion object {
        const val DEFAULT_BACKFILL_DAYS = 7
    }
}