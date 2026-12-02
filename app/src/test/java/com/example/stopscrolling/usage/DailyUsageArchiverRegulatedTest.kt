package com.example.stopscrolling.usage

import com.example.stopscrolling.data.DailyUsage
import com.example.stopscrolling.data.repository.DailyUsageRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

/** US-31: the archive also keeps the usage of the regulated apps. */
@OptIn(ExperimentalCoroutinesApi::class)
class DailyUsageArchiverRegulatedTest {

    private val testDispatcher = StandardTestDispatcher()
    private val zone = TimeZone.getTimeZone("Europe/Helsinki")
    private val minute = 60_000L

    private fun timeOf(day: Int, hour: Int, minute: Int): Long {
        return Calendar.getInstance(zone).apply {
            set(2026, Calendar.NOVEMBER, day, hour, minute, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    private fun archiver(
        repository: DailyUsageRepository,
        regulated: suspend (Long, Long) -> Long?
    ) = DailyUsageArchiver(
        repository = repository,
        hasPermission = { true },
        computeRangeTotalMillis = { _, _ -> 120 * 60_000L },
        computeRangeRegulatedMillis = regulated,
        maxBackfillDays = 1,
        timeZoneProvider = { zone },
        ioDispatcher = testDispatcher
    )

    @Test
    fun archive_savesTheRegulatedTotalNextToTheTotal() = runTest(testDispatcher) {
        val repo = FakeRepository()
        val queriedRanges = mutableListOf<Pair<Long, Long>>()

        val count = archiver(repo) { start, end ->
            queriedRanges.add(start to end)
            7 * minute
        }.archiveMissingDaysIfNeeded(timeOf(26, 0, 1))

        val dayStart = timeOf(25, 0, 0)
        assertEquals(1, count)
        assertEquals(listOf(dayStart to timeOf(26, 0, 0)), queriedRanges)
        assertEquals(
            DailyUsage(
                dayStartMillis = dayStart,
                totalMillis = 120 * minute,
                regulatedMillis = 7 * minute
            ),
            repo.getByDayStart(dayStart)
        )
    }

    @Test
    fun archive_withUnknownRegulatedTotal_savesNullAndNotZero() = runTest(testDispatcher) {
        val repo = FakeRepository()

        // For example there is no group yet
        archiver(repo) { _, _ -> null }.archiveMissingDaysIfNeeded(timeOf(26, 0, 1))

        val saved = repo.getByDayStart(timeOf(25, 0, 0))
        assertEquals(120 * minute, saved?.totalMillis)
        assertNull(saved?.regulatedMillis)
    }

    @Test
    fun archive_keepsZeroRegulatedMinutesAsZero() = runTest(testDispatcher) {
        val repo = FakeRepository()

        archiver(repo) { _, _ -> 0L }.archiveMissingDaysIfNeeded(timeOf(26, 0, 1))

        assertEquals(0L, repo.getByDayStart(timeOf(25, 0, 0))?.regulatedMillis)
    }

    @Test
    fun archive_clampsNegativeRegulatedTotalToZero() = runTest(testDispatcher) {
        val repo = FakeRepository()

        archiver(repo) { _, _ -> -3_000L }.archiveMissingDaysIfNeeded(timeOf(26, 0, 1))

        assertEquals(0L, repo.getByDayStart(timeOf(25, 0, 0))?.regulatedMillis)
    }

    @Test
    fun archive_doesNotRecomputeADayThatIsAlreadyArchived() = runTest(testDispatcher) {
        val repo = FakeRepository()
        val dayStart = timeOf(25, 0, 0)
        // Archived before US-31: the regulated total is unknown and stays unknown
        repo.save(DailyUsage(dayStartMillis = dayStart, totalMillis = 30 * minute))

        var queryCount = 0
        val count = archiver(repo) { _, _ ->
            queryCount++
            5 * minute
        }.archiveMissingDaysIfNeeded(timeOf(26, 0, 1))

        assertEquals(0, count)
        assertEquals(0, queryCount)
        assertNull(repo.getByDayStart(dayStart)?.regulatedMillis)
    }

    private class FakeRepository : DailyUsageRepository {
        private val records = mutableMapOf<Long, DailyUsage>()

        override suspend fun getByDayStart(dayStartMillis: Long): DailyUsage? =
            records[dayStartMillis]

        override suspend fun save(dailyUsage: DailyUsage) {
            records[dailyUsage.dayStartMillis] = dailyUsage
        }

        override suspend fun getAll(): List<DailyUsage> =
            records.values.sortedByDescending { it.dayStartMillis }

        override suspend fun getUsageInRange(
            startMillis: Long,
            endMillis: Long
        ): List<DailyUsage> =
            records.values
                .filter { it.dayStartMillis in startMillis until endMillis }
                .sortedBy { it.dayStartMillis }

        override suspend fun getUsageForWeek(nowMillis: Long): List<DailyUsage> =
            getUsageInRange(
                WeekBoundary.startOfWeekMillis(nowMillis),
                WeekBoundary.startOfNextWeekMillis(nowMillis)
            )

        override suspend fun getUsageForMonth(nowMillis: Long): List<DailyUsage> =
            getUsageInRange(
                MonthBoundary.startOfMonthMillis(nowMillis),
                MonthBoundary.startOfNextMonthMillis(nowMillis)
            )
    }
}
