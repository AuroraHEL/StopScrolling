package com.example.stopscrolling.pedometer

import kotlin.math.roundToLong

/**
 * Pure Kotlin tracker that converts cumulative [android.hardware.Sensor.TYPE_STEP_COUNTER]
 * readings into challenge progress starting from zero.
 *
 * Handles:
 * - Recording the first reading as the session baseline.
 * - Computing non-negative deltas from the baseline.
 * - Detecting device reboots (when the cumulative counter drops) and restarting progress safely.
 * - Locking into [StepCounterState.Completed] once [targetSteps] is reached.
 */
class StepCounterTracker(
    val targetSteps: Int = WalkingChallengeConfig.TARGET_STEPS
) {
    init {
        require(targetSteps > 0) { "targetSteps must be positive, was $targetSteps" }
    }

    private var baselineSteps: Long? = null
    private var lastRawSteps: Long? = null
    private var state: StepCounterState = StepCounterState.Idle

    /** Returns the current state without mutating tracker values. */
    fun currentState(): StepCounterState = state

    /**
     * Starts a fresh tracking session at 0 steps, clearing any previous baseline.
     */
    fun start(): StepCounterState {
        baselineSteps = null
        lastRawSteps = null
        state = StepCounterState.Tracking(stepsTaken = 0, targetSteps = targetSteps)
        return state
    }

    /**
     * Resets the tracker back to [StepCounterState.Idle].
     */
    fun reset(): StepCounterState {
        baselineSteps = null
        lastRawSteps = null
        state = StepCounterState.Idle
        return state
    }

    /**
     * Processes a cumulative step count emitted by Sensor.TYPE_STEP_COUNTER.
     *
     * @param cumulativeSteps Total steps since last device boot from SensorEvent.values[0].
     * @return Updated [StepCounterState].
     */
    fun onSensorReading(cumulativeSteps: Float): StepCounterState {
        if (state is StepCounterState.Completed) {
            return state
        }

        if (!cumulativeSteps.isFinite() || cumulativeSteps < 0f) {
            return state
        }

        val currentRaw = cumulativeSteps.roundToLong()
        val previousRaw = lastRawSteps

        if (baselineSteps == null || previousRaw == null) {
            baselineSteps = currentRaw
            lastRawSteps = currentRaw
            state = StepCounterState.Tracking(stepsTaken = 0, targetSteps = targetSteps)
            return state
        }

        if (currentRaw < previousRaw) {
            baselineSteps = currentRaw
            lastRawSteps = currentRaw
            state = StepCounterState.Tracking(stepsTaken = 0, targetSteps = targetSteps)
            return state
        }

        lastRawSteps = currentRaw
        val delta = (currentRaw - baselineSteps!!).coerceAtLeast(0L)

        state = if (delta >= targetSteps) {
            StepCounterState.Completed(targetSteps = targetSteps)
        } else {
            StepCounterState.Tracking(
                stepsTaken = delta.toInt(),
                targetSteps = targetSteps
            )
        }
        return state
    }
}