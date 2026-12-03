package com.example.stopscrolling.ui.statistics

import com.example.stopscrolling.data.DailyUsage
import com.example.stopscrolling.data.repository.DailyUsageRepository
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
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

@OptIn(ExperimentalCoroutinesApi::class)
class StatisticsViewModelTest {

    private val testDispatcher = StandardTestDispatcher()
    private val zone = TimeZone.getTimeZone("Europe/Helsinki")

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun teardown() {
        Dispatchers.resetMain()
    }

    private fun dayStart(day: Int): Long {
        return Calendar.getInstance(zone).apply {
            set(2026, Calendar.DECEMBER, day, 0, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    // Wed Dec 9, 2026 at 14:00. The week is Mon Dec 7 to Sun Dec 13.
    private val nowMillis: Long = dayStart(9) + 14 * 60 * 60_000L

    private fun minutes(value: Long): Long = value * 60_000L

    private fun viewModel(
        repository: FakeDailyUsageRepository = FakeDailyUsageRepository(),
        hasPermission: () -> Boolean = { true },
        loadTodayTotalMillis: () -> Long = { minutes(45) }
    ) = StatisticsViewModel(
        repository = repository,
        hasPermission = hasPermission,
        loadTodayTotalMillis = loadTodayTotalMillis,
        nowProvider = { nowMillis },
        timeZoneProvider = { zone },
        ioDispatcher = testDispatcher
    )

    @Test
    fun initialState_isLoadingOnTheWeekView() {
        val state = viewModel().uiState.value

        assertTrue(state.isLoading)
        assertEquals(StatisticsPeriod.WEEK, state.selectedPeriod)
        assertNull(state.weekly)
        assertNull(state.monthly)
        assertFalse(state.hasError)
    }

    @Test
    fun refresh_buildsTheWeeklyAndTheMonthlyChartsWithTodayLive() = runTest(testDispatcher) {
        val repository = FakeDailyUsageRepository(
            week = listOf(DailyUsage(dayStart(8), minutes(20))),
            month = listOf(
                DailyUsage(dayStart(1), minutes(90)),
                DailyUsage(dayStart(8), minutes(20))
            )
        )
        val vm = viewModel(repository)

        vm.refresh()
        advanceUntilIdle()

        val state = vm.uiState.value
        assertFalse(state.isLoading)
        assertFalse(state.hasError)

        // Week: Tue Dec 8 is archived and Wed Dec 9 (today) is live.
        val weekly = state.weekly
        assertNotNull(weekly)
        assertEquals(minutes(20), weekly!!.days[1].totalMillis)
        assertEquals(minutes(45), weekly.days[2].totalMillis)
        assertTrue(weekly.days[2].isToday)

        // Month: week 1 (Dec 1 to 6) has 90 min, week 2 (Dec 7 to 13) has 20 + 45 min.
        val monthly = state.monthly
        assertNotNull(monthly)
        assertEquals(minutes(90), monthly!!.weeks[0].totalMillis)
        assertEquals(minutes(65), monthly.weeks[1].totalMillis)
        assertTrue(monthly.weeks[1].isCurrentWeek)
    }

    @Test
    fun selectPeriod_switchesTheViewWithoutReadingTheDatabaseAgain() = runTest(testDispatcher) {
        val repository = FakeDailyUsageRepository()
        val vm = viewModel(repository)
        vm.refresh()
        advanceUntilIdle()
        val weekCalls = repository.weekCalls
        val monthCalls = repository.monthCalls

        vm.selectPeriod(StatisticsPeriod.MONTH)
        assertEquals(StatisticsPeriod.MONTH, vm.uiState.value.selectedPeriod)

        vm.selectPeriod(StatisticsPeriod.WEEK)
        assertEquals(StatisticsPeriod.WEEK, vm.uiState.value.selectedPeriod)

        assertEquals(weekCalls, repository.weekCalls)
        assertEquals(monthCalls, repository.monthCalls)
    }

    @Test
    fun refresh_withoutPermission_keepsArchivedDaysAndTodayHasNoData() = runTest(testDispatcher) {
        var liveWasRead = false
        val repository = FakeDailyUsageRepository(
            week = listOf(DailyUsage(dayStart(8), minutes(20)))
        )
        val vm = viewModel(
            repository = repository,
            hasPermission = { false },
            loadTodayTotalMillis = {
                liveWasRead = true
                minutes(45)
            }
        )

        vm.refresh()
        advanceUntilIdle()

        val weekly = vm.uiState.value.weekly
        assertNotNull(weekly)
        assertFalse(liveWasRead)
        assertEquals(minutes(20), weekly!!.days[1].totalMillis)
        assertNull(weekly.days[2].totalMillis)
        assertFalse(vm.uiState.value.hasError)
    }

    @Test
    fun refresh_whenTheLiveTotalFails_stillShowsArchivedDays() = runTest(testDispatcher) {
        val repository = FakeDailyUsageRepository(
            week = listOf(DailyUsage(dayStart(8), minutes(20)))
        )
        val vm = viewModel(
            repository = repository,
            loadTodayTotalMillis = { throw SecurityException("Usage Access revoked") }
        )

        vm.refresh()
        advanceUntilIdle()

        val state = vm.uiState.value
        assertFalse(state.hasError)
        assertFalse(state.isLoading)
        assertEquals(minutes(20), state.weekly!!.days[1].totalMillis)
        assertNull(state.weekly!!.days[2].totalMillis)
    }

    @Test
    fun refresh_whenTheDatabaseFails_showsAnErrorAndRetryRecovers() = runTest(testDispatcher) {
        val repository = FakeDailyUsageRepository(failing = true)
        val vm = viewModel(repository)

        vm.refresh()
        advanceUntilIdle()

        assertTrue(vm.uiState.value.hasError)
        assertFalse(vm.uiState.value.isLoading)
        assertNull(vm.uiState.value.weekly)

        // The error is gone and the loading indicator is back as soon as the user retries.
        repository.failing = false
        vm.refresh()
        assertTrue(vm.uiState.value.isLoading)
        assertFalse(vm.uiState.value.hasError)

        advanceUntilIdle()

        assertFalse(vm.uiState.value.isLoading)
        assertFalse(vm.uiState.value.hasError)
        assertNotNull(vm.uiState.value.weekly)
        assertNotNull(vm.uiState.value.monthly)
    }

    @Test
    fun refresh_whenChartsAreAlreadyShown_doesNotShowTheLoadingIndicatorAgain() = runTest(testDispatcher) {
        val vm = viewModel()
        vm.refresh()
        advanceUntilIdle()

        vm.refresh()

        assertFalse(vm.uiState.value.isLoading)
        assertNotNull(vm.uiState.value.weekly)
        advanceUntilIdle()
        assertFalse(vm.uiState.value.isLoading)
    }

    @Test
    fun refresh_keepsTheSelectedPeriod() = runTest(testDispatcher) {
        val vm = viewModel()
        vm.selectPeriod(StatisticsPeriod.MONTH)

        vm.refresh()
        advanceUntilIdle()

        assertEquals(StatisticsPeriod.MONTH, vm.uiState.value.selectedPeriod)
    }

    @Test
    fun refresh_withoutAnyData_givesChartsWithNoData() = runTest(testDispatcher) {
        val vm = viewModel(
            repository = FakeDailyUsageRepository(),
            hasPermission = { false }
        )

        vm.refresh()
        advanceUntilIdle()

        assertFalse(vm.uiState.value.weekly!!.hasAnyData)
        assertFalse(vm.uiState.value.monthly!!.hasAnyData)
    }

    private class FakeDailyUsageRepository(
        private val week: List<DailyUsage> = emptyList(),
        private val month: List<DailyUsage> = emptyList(),
        var failing: Boolean = false
    ) : DailyUsageRepository {

        var weekCalls = 0
            private set
        var monthCalls = 0
            private set

        override suspend fun getByDayStart(dayStartMillis: Long): DailyUsage? = null

        override suspend fun save(dailyUsage: DailyUsage) = Unit

        override suspend fun getAll(): List<DailyUsage> = emptyList()

        override suspend fun getUsageInRange(
            startMillis: Long,
            endMillis: Long
        ): List<DailyUsage> = emptyList()

        override suspend fun getUsageForWeek(nowMillis: Long): List<DailyUsage> {
            weekCalls++
            if (failing) throw IllegalStateException("database error")
            return week
        }

        override suspend fun getUsageForMonth(nowMillis: Long): List<DailyUsage> {
            monthCalls++
            if (failing) throw IllegalStateException("database error")
            return month
        }
    }
}
