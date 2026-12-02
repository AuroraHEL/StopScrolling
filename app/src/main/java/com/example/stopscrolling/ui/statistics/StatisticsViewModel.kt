package com.example.stopscrolling.ui.statistics

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.stopscrolling.StopScrollingApp
import com.example.stopscrolling.data.repository.DailyUsageRepository
import com.example.stopscrolling.hasUsageStatsPermission
import com.example.stopscrolling.usage.MonthlyChartData
import com.example.stopscrolling.usage.MonthlyChartDataBuilder
import com.example.stopscrolling.usage.WeeklyChartData
import com.example.stopscrolling.usage.WeeklyChartDataBuilder
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.TimeZone

/** The two views of the statistics screen (US-29). */
enum class StatisticsPeriod { WEEK, MONTH }

/**
 * UI state of the statistics screen (US-29).
 *
 * Both charts are loaded together, so changing [selectedPeriod] is instant and
 * does not need to read the database again.
 */
data class StatisticsUiState(
    val selectedPeriod: StatisticsPeriod = StatisticsPeriod.WEEK,
    val weekly: WeeklyChartData? = null,
    val monthly: MonthlyChartData? = null,
    val isLoading: Boolean = true,
    val hasError: Boolean = false
)

/**
 * Loads the archived days of the current week and month from [repository] (Room) and
 * combines them with today's live total (US-27) for [StatisticsScreen] (US-29).
 *
 * Today is not archived yet (it is saved at midnight), so its bar uses the live value.
 * If the Usage Access permission is missing, the archived days are still shown and today
 * has no data.
 */
class StatisticsViewModel(
    private val repository: DailyUsageRepository,
    private val hasPermission: () -> Boolean,
    private val loadTodayTotalMillis: () -> Long,
    private val nowProvider: () -> Long = { System.currentTimeMillis() },
    private val timeZoneProvider: () -> TimeZone = { TimeZone.getDefault() },
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) : ViewModel() {

    private val _uiState = MutableStateFlow(StatisticsUiState())
    val uiState: StateFlow<StatisticsUiState> = _uiState.asStateFlow()
    private var refreshJob: Job? = null

    /** Shows the week view or the month view. The data is already loaded. */
    fun selectPeriod(period: StatisticsPeriod) {
        _uiState.update { it.copy(selectedPeriod = period) }
    }

    /** Reloads the archived days and today's live total, and rebuilds both charts. */
    fun refresh() {
        refreshJob?.cancel()

        // The loading indicator is only for the first load and for a retry after an error.
        // A refresh when the screen comes back keeps the charts on screen.
        if (_uiState.value.weekly == null || _uiState.value.hasError) {
            _uiState.update { it.copy(isLoading = true, hasError = false) }
        }

        refreshJob = viewModelScope.launch {
            try {
                val nowMillis = nowProvider()
                val zone = timeZoneProvider()
                val todayLiveMillis = loadTodayLiveMillis()
                val weekDays = repository.getUsageForWeek(nowMillis)
                val monthDays = repository.getUsageForMonth(nowMillis)

                _uiState.update {
                    it.copy(
                        weekly = WeeklyChartDataBuilder.build(weekDays, todayLiveMillis, nowMillis, zone),
                        monthly = MonthlyChartDataBuilder.build(monthDays, todayLiveMillis, nowMillis, zone),
                        isLoading = false,
                        hasError = false
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _uiState.update { it.copy(isLoading = false, hasError = true) }
            }
        }
    }

    // Today's live total, or null when it cannot be read. A problem here must not hide
    // the archived days, so it never fails the whole screen.
    private suspend fun loadTodayLiveMillis(): Long? {
        if (!hasPermission()) return null
        return try {
            withContext(ioDispatcher) { loadTodayTotalMillis() }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as StopScrollingApp
                StatisticsViewModel(
                    repository = app.dailyUsageRepository,
                    hasPermission = { hasUsageStatsPermission(app) },
                    loadTodayTotalMillis = { app.dailyUsageProvider.getTodayTotalUsageMillis() }
                )
            }
        }
    }
}
