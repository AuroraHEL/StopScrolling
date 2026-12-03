package com.example.stopscrolling.ui.dashboard

import com.example.stopscrolling.data.DailyUsage
import com.example.stopscrolling.data.repository.DailyUsageRepository
import com.example.stopscrolling.usage.MonthBoundary
import com.example.stopscrolling.usage.WeekBoundary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

/** US-31: the ViewModel of the streak card. */
@OptIn(ExperimentalCoroutinesApi::class)
class StreakViewModelTest {

    private val testDispatcher = StandardTestDispatcher()
    private val zone = TimeZone.getTimeZone("Europe/Helsinki")
    private val minute = 60_000L

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun teardown() {
        Dispatchers.resetMain()
    }

    private fun timeOf(day: Int, hour: Int = 0): Long {
        return Calendar.getInstance(zone).apply {
            set(2026, Calendar.NOVEMBER, day, hour, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    private fun day(day: Int, regulatedMinutes: Long?) = DailyUsage(
        dayStartMillis = timeOf(day),
        totalMillis = 60 * minute,
        regulatedMillis = regulatedMinutes?.let { it * minute }
    )

    private fun viewModel(
        repository: DailyUsageRepository,
        nowMillis: Long = timeOf(26, hour = 10)
    ) = StreakViewModel(
        repository = repository,
        nowMillis = { nowMillis },
        timeZoneProvider = { zone }
    )

    @Test
    fun initialState_isLoadingWithoutStreak() {
        val viewModel = viewModel(FakeRepository())

        assertTrue(viewModel.uiState.value.isLoading)
        assertEquals(0, viewModel.uiState.value.streakDays)
    }

    @Test
    fun refreshStreak_computesTheStreakFromTheArchivedDays() = runTest(testDispatcher) {
        val repository = FakeRepository(day(25, 2), day(24, 0), day(23, 8))
        val viewModel = viewModel(repository)

        viewModel.refreshStreak()
        advanceUntilIdle()

        assertFalse(viewModel.uiState.value.isLoading)
        assertEquals(3, viewModel.uiState.value.streakDays)
    }

    @Test
    fun refreshStreak_withoutArchivedDays_isZeroAndNotLoading() = runTest(testDispatcher) {
        val viewModel = viewModel(FakeRepository())

        viewModel.refreshStreak()
        advanceUntilIdle()

        assertFalse(viewModel.uiState.value.isLoading)
        assertEquals(0, viewModel.uiState.value.streakDays)
    }

    @Test
    fun refreshStreak_whenADayIsOverTheLimit_stopsTheStreak() = runTest(testDispatcher) {
        val repository = FakeRepository(day(25, 3), day(24, 45), day(23, 1))
        val viewModel = viewModel(repository)

        viewModel.refreshStreak()
        advanceUntilIdle()

        assertEquals(1, viewModel.uiState.value.streakDays)
    }

    @Test
    fun refreshStreak_picksUpANewlyArchivedDay() = runTest(testDispatcher) {
        val repository = FakeRepository(day(25, 3))
        var now = timeOf(26, hour = 23)
        val viewModel = StreakViewModel(
            repository = repository,
            nowMillis = { now },
            timeZoneProvider = { zone }
        )

        viewModel.refreshStreak()
        advanceUntilIdle()
        assertEquals(1, viewModel.uiState.value.streakDays)

        // Midnight: the 26th is finished and archived
        repository.save(day(26, 4))
        now = timeOf(27, hour = 0) + 5 * minute
        viewModel.refreshStreak()
        advanceUntilIdle()

        assertEquals(2, viewModel.uiState.value.streakDays)
    }

    @Test
    fun refreshStreak_whenReadingFails_keepsTheLastValueAndStopsLoading() =
        runTest(testDispatcher) {
            val repository = FakeRepository(day(25, 3), day(24, 3))
            val viewModel = viewModel(repository)

            viewModel.refreshStreak()
            advanceUntilIdle()
            assertEquals(2, viewModel.uiState.value.streakDays)

            repository.failing = true
            viewModel.refreshStreak()
            advanceUntilIdle()

            assertFalse(viewModel.uiState.value.isLoading)
            assertEquals(2, viewModel.uiState.value.streakDays)
        }

    @Test
    fun refreshStreak_whenFirstReadFails_stopsLoadingWithZero() = runTest(testDispatcher) {
        val repository = FakeRepository().apply { failing = true }
        val viewModel = viewModel(repository)

        viewModel.refreshStreak()
        advanceUntilIdle()

        assertFalse(viewModel.uiState.value.isLoading)
        assertEquals(0, viewModel.uiState.value.streakDays)
    }

    private class FakeRepository(vararg initial: DailyUsage) : DailyUsageRepository {
        private val records = initial.associateBy { it.dayStartMillis }.toMutableMap()
        var failing = false

        override suspend fun getByDayStart(dayStartMillis: Long): DailyUsage? =
            records[dayStartMillis]

        override suspend fun save(dailyUsage: DailyUsage) {
            records[dailyUsage.dayStartMillis] = dailyUsage
        }

        override suspend fun getAll(): List<DailyUsage> {
            if (failing) throw IllegalStateException("Room is not available")
            return records.values.sortedByDescending { it.dayStartMillis }
        }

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
