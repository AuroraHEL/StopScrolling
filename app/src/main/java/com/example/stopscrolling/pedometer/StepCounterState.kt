package com.example.stopscrolling.pedometer

/**
 * Configuration constants for the walking challenge (US-20).
 * Kept in one place so future stories (such as US-22) can scale the target dynamically.
 */
object WalkingChallengeConfig {
    const val TARGET_STEPS: Int = 100
}

/**
 * Represents the lifecycle and live progress of a step-counter challenge session.
 */
sealed interface StepCounterState {

    data object Idle : StepCounterState

    data class Tracking(
        val stepsTaken: Int,
        val targetSteps: Int
    ) : StepCounterState {
        val progress: Float
            get() = if (targetSteps <= 0) {
                1f
            } else {
                (stepsTaken.toFloat() / targetSteps.toFloat()).coerceIn(0f, 1f)
            }
    }

    data class Completed(
        val targetSteps: Int
    ) : StepCounterState {
        val stepsTaken: Int get() = targetSteps
        val progress: Float get() = 1f
    }

    data object SensorUnavailable : StepCounterState
}