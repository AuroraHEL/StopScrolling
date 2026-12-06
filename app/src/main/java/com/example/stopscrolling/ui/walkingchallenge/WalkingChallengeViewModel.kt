package com.example.stopscrolling.ui.walkingchallenge

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.stopscrolling.StopScrollingApp
import com.example.stopscrolling.pedometer.AndroidStepCounterListener
import com.example.stopscrolling.pedometer.StepCounterSource
import com.example.stopscrolling.pedometer.StepCounterState
import com.example.stopscrolling.pedometer.WalkingChallengeConfig
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Immutable UI state for [WalkingChallengeScreen] (US-20).
 */
data class WalkingChallengeUiState(
    val stepsTaken: Int = 0,
    val targetSteps: Int = WalkingChallengeConfig.TARGET_STEPS,
    val progress: Float = 0f,
    val isTracking: Boolean = false,
    val isCompleted: Boolean = false,
    val isSensorUnavailable: Boolean = false
) {
    /** Number of steps left before the target is reached, never negative. */
    val remainingSteps: Int
        get() = (targetSteps - stepsTaken).coerceAtLeast(0)

    /** Completion percentage (0 to 100) for screen readers. */
    val progressPercent: Int
        get() = (progress.coerceIn(0f, 1f) * 100f).roundToInt()
}

/**
 * Coordinates the step counter listener with [WalkingChallengeScreen] (US-20).
 *
 * Manages both the hardware sensor and the state-collection coroutine inside
 * [startChallenge] / [cancelChallenge], so nothing leaks when hosted inside a
 * WindowManager overlay where [onCleared] is not invoked.
 */
class WalkingChallengeViewModel(
    private val stepCounterSource: StepCounterSource,
    private val targetSteps: Int = WalkingChallengeConfig.TARGET_STEPS
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        stepCounterSource.state.value.toUiState(targetSteps)
    )
    val uiState: StateFlow<WalkingChallengeUiState> = _uiState.asStateFlow()

    private var collectJob: Job? = null
    private var completionConsumed: Boolean = false

    /** Starts a fresh walking challenge session and resets the one-shot completion guard. */
    fun startChallenge() {
        collectJob?.cancel()
        completionConsumed = false
        stepCounterSource.start(targetSteps)
        _uiState.value = stepCounterSource.state.value.toUiState(targetSteps)
        collectJob = viewModelScope.launch {
            stepCounterSource.state.collect { sensorState ->
                _uiState.value = sensorState.toUiState(targetSteps)
            }
        }
    }

    /** Stops the hardware step counter sensor, cancels state collection, and resets state. */
    fun cancelChallenge() {
        collectJob?.cancel()
        collectJob = null
        completionConsumed = false
        stepCounterSource.stop()
        _uiState.value = stepCounterSource.state.value.toUiState(targetSteps)
    }

    /**
     * Returns true at most once per completed session so callers only grant the +15 min
     * extension a single time even across recompositions.
     */
    fun consumeCompletionIfNeeded(): Boolean {
        if (!_uiState.value.isCompleted || completionConsumed) {
            return false
        }
        completionConsumed = true
        return true
    }

    override fun onCleared() {
        collectJob?.cancel()
        collectJob = null
        stepCounterSource.stop()
        super.onCleared()
    }

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as StopScrollingApp
                WalkingChallengeViewModel(
                    stepCounterSource = AndroidStepCounterListener(app)
                )
            }
        }
    }
}

internal fun StepCounterState.toUiState(
    defaultTargetSteps: Int = WalkingChallengeConfig.TARGET_STEPS
): WalkingChallengeUiState = when (this) {
    StepCounterState.Idle -> WalkingChallengeUiState(
        stepsTaken = 0,
        targetSteps = defaultTargetSteps,
        progress = 0f,
        isTracking = false,
        isCompleted = false,
        isSensorUnavailable = false
    )

    is StepCounterState.Tracking -> WalkingChallengeUiState(
        stepsTaken = stepsTaken,
        targetSteps = targetSteps,
        progress = progress,
        isTracking = true,
        isCompleted = false,
        isSensorUnavailable = false
    )

    is StepCounterState.Completed -> WalkingChallengeUiState(
        stepsTaken = stepsTaken,
        targetSteps = targetSteps,
        progress = 1f,
        isTracking = false,
        isCompleted = true,
        isSensorUnavailable = false
    )

    StepCounterState.SensorUnavailable -> WalkingChallengeUiState(
        stepsTaken = 0,
        targetSteps = defaultTargetSteps,
        progress = 0f,
        isTracking = false,
        isCompleted = false,
        isSensorUnavailable = true
    )
}