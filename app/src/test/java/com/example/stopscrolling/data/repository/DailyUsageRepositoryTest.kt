package com.example.stopscrolling.data.repository

import com.example.stopscrolling.data.DailyUsage
import com.example.stopscrolling.data.DailyUsageDao
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

@OptIn(ExperimentalCoroutinesApi::class)
class DailyUsageRepositoryTest {

    private val testDispatcher = StandardTestDispatcher()
    private val zone = TimeZone.getTimeZone("Europe/Helsinki")

    private fun dayStart(year: Int, month: Int, day: Int): Long {
        return Calendar.getInstance(zone).apply {
            set(year, month, day, 0, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    private fun timeOf(year: Int, month: Int, day: Int, hour: Int, minute: Int): Long {
        return Calendar.getInstance(zone).apply {
            set(year, month, day, hour, minute, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    @Test
    fun getUsageForWeek_returnsOnlyMondayToSundayChronologically() = runTest(testDispatcher) {
        val dao = FakeDailyUsageDao()
        val repository = RoomDailyUsageRepository(
            dao = dao,
            timeZoneProvider = { zone },
            ioDispatcher = testDispatcher
        )

        // Week of Monday Nov 30, 2026 to Sunday Dec 6, 2026
        val prevSunday = DailyUsage(dayStart(2026, Calendar.NOVEMBER, 29), 50 * 60_000L)
        val monday = DailyUsage(dayStart(2026, Calendar.NOVEMBER, 30), 60 * 60_000L)
        val wednesday = DailyUsage(dayStart(2026, Calendar.DECEMBER, 2), 90 * 60_000L)
        val sunday = DailyUsage(dayStart(2026, Calendar.DECEMBER, 6), 45 * 60_000L)
        val nextMonday = DailyUsage(dayStart(2026, Calendar.DECEMBER, 7), 30 * 60_000L)

        // Insert out of order to verify chronological sorting
        listOf(nextMonday, sunday, prevSunday, wednesday, monday).forEach {
            repository.save(it)
        }

        val result = repository.getUsageForWeek(
            nowMillis = timeOf(2026, Calendar.DECEMBER, 2, 15, 0)
        )

        assertEquals(listOf(monday, wednesday, sunday), result)
    }

    @Test
    fun getUsageForMonth_returnsOnlyDaysInCurrentMonthIncludingMidWeekStart() =
        runTest(testDispatcher) {
            val dao = FakeDailyUsageDao()
            val repository = RoomDailyUsageRepository(
                dao = dao,
                timeZoneProvider = { zone },
                ioDispatcher = testDispatcher
            )

            // December 2026 starts on a Tuesday (mid-week)
            val nov30 = DailyUsage(dayStart(2026, Calendar.NOVEMBER, 30), 40 * 60_000L)
            val dec1 = DailyUsage(dayStart(2026, Calendar.DECEMBER, 1), 75 * 60_000L)
            val dec15 = DailyUsage(dayStart(2026, Calendar.DECEMBER, 15), 25 * 60_000L)
            val dec31 = DailyUsage(dayStart(2026, Calendar.DECEMBER, 31), 55 * 60_000L)
            val jan1 = DailyUsage(dayStart(2027, Calendar.JANUARY, 1), 20 * 60_000L)

            listOf(jan1, dec31, nov30, dec15, dec1).forEach {
                repository.save(it)
            }

            val result = repository.getUsageForMonth(
                nowMillis = timeOf(2026, Calendar.DECEMBER, 15, 18, 0)
            )

            assertEquals(listOf(dec1, dec15, dec31), result)
        }

    @Test
    fun getUsageInRange_withInvalidOrEmptyRange_returnsEmptyList() = runTest(testDispatcher) {
        val dao = FakeDailyUsageDao()
        val repository = RoomDailyUsageRepository(
            dao = dao,
            timeZoneProvider = { zone },
            ioDispatcher = testDispatcher
        )

        val day = dayStart(2026, Calendar.DECEMBER, 2)
        repository.save(DailyUsage(day, 60 * 60_000L))

        assertTrue(repository.getUsageInRange(day, day).isEmpty())
        assertTrue(repository.getUsageInRange(day + 1_000L, day).isEmpty())
    }

    private class FakeDailyUsageDao : DailyUsageDao {
        private val rows = mutableMapOf<Long, DailyUsage>()

        override suspend fun upsert(dailyUsage: DailyUsage) {
            rows[dailyUsage.dayStartMillis] = dailyUsage
        }

        override suspend fun getByDayStart(dayStartMillis: Long): DailyUsage? =
            rows[dayStartMillis]

        override suspend fun getAll(): List<DailyUsage> =
            rows.values.sortedByDescending { it.dayStartMillis }

        override suspend fun getUsageInRange(
            startMillis: Long,
            endMillis: Long
        ): List<DailyUsage> =
            rows.values
                .filter { it.dayStartMillis >= startMillis && it.dayStartMillis < endMillis }
                .sortedBy { it.dayStartMillis }
    }
}