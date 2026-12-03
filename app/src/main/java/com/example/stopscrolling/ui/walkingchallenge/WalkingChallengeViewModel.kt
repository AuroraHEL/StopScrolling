package com.example.stopscrolling.ui.walkingchallenge

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.stopscrolling.pedometer.StepCounterSource
import com.example.stopscrolling.pedometer.StepCounterState
import com.example.stopscrolling.pedometer.WalkingChallengeConfig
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
    val remainingSteps: Int
        get() = (targetSteps - stepsTaken).coerceAtLeast(0)

    val progressPercent: Int
        get() = (progress.coerceIn(0f, 1f) * 100f).roundToInt()
}

/**
 * Coordinates the step counter listener with [WalkingChallengeScreen] (US-20).
 *
 * Ensures the hardware sensor is always stopped on cancel or disposal and tracks a
 * one-shot completion guard so a completed challenge grants its extension only once.
 */
class WalkingChallengeViewModel(
    private val stepCounterSource: StepCounterSource,
    private val targetSteps: Int = WalkingChallengeConfig.TARGET_STEPS
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        stepCounterSource.state.value.toUiState(targetSteps)
    )
    val uiState: StateFlow<WalkingChallengeUiState> = _uiState.asStateFlow()

    private var completionConsumed: Boolean = false

    init {
        viewModelScope.launch {
            stepCounterSource.state.collect { sensorState ->
                _uiState.value = sensorState.toUiState(targetSteps)
            }
        }
    }

    fun startChallenge() {
        completionConsumed = false
        stepCounterSource.start(targetSteps)
        _uiState.value = stepCounterSource.state.value.toUiState(targetSteps)
    }

    fun cancelChallenge() {
        completionConsumed = false
        stepCounterSource.stop()
        _uiState.value = stepCounterSource.state.value.toUiState(targetSteps)
    }

    fun consumeCompletionIfNeeded(): Boolean {
        if (!_uiState.value.isCompleted || completionConsumed) {
            return false
        }
        completionConsumed = true
        return true
    }

    override fun onCleared() {
        stepCounterSource.stop()
        super.onCleared()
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