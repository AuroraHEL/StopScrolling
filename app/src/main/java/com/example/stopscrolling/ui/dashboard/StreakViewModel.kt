package com.example.stopscrolling.ui.dashboard

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.stopscrolling.StopScrollingApp
import com.example.stopscrolling.data.repository.DailyUsageRepository
import com.example.stopscrolling.usage.StreakCalculator
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.TimeZone

/** UI state for the Dashboard streak card (US-31). */
data class StreakUiState(
    val streakDays: Int = 0,
    val isLoading: Boolean = true
)

/**
 * Computes the daily streak from the archived days in Room (US-31).
 * The value is never stored: it is computed again from the data, so it survives restarts.
 */
class StreakViewModel(
    private val repository: DailyUsageRepository,
    private val nowMillis: () -> Long = { System.currentTimeMillis() },
    private val timeZoneProvider: () -> TimeZone = { TimeZone.getDefault() }
) : ViewModel() {

    private val _uiState = MutableStateFlow(StreakUiState())
    val uiState: StateFlow<StreakUiState> = _uiState.asStateFlow()

    /** Reads the archived days again and updates the streak. */
    fun refreshStreak() {
        viewModelScope.launch {
            try {
                val days = repository.getAll()
                val streak = StreakCalculator.currentStreak(
                    days = days,
                    nowMillis = nowMillis(),
                    timeZone = timeZoneProvider()
                )
                _uiState.update { it.copy(streakDays = streak, isLoading = false) }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // The streak is not essential: we keep the last value and stop the loading
                _uiState.update { it.copy(isLoading = false) }
            }
        }
    }

    companion object {
        // A new day can be archived while the dashboard is open (midnight)
        const val REFRESH_INTERVAL_MILLIS = 60_000L

        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as StopScrollingApp
                StreakViewModel(app.dailyUsageRepository)
            }
        }
    }
}
