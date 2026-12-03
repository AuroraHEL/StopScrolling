package com.example.stopscrolling.pedometer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StepCounterTrackerTest {

    @Test
    fun defaultTargetConstant_is100Steps() {
        assertEquals(100, WalkingChallengeConfig.TARGET_STEPS)
    }

    @Test(expected = IllegalArgumentException::class)
    fun nonPositiveTarget_throwsIllegalArgumentException() {
        StepCounterTracker(targetSteps = 0)
    }

    @Test
    fun initialState_isIdle() {
        val tracker = StepCounterTracker(targetSteps = 100)

        assertEquals(StepCounterState.Idle, tracker.currentState())
    }

    @Test
    fun start_transitionsToTrackingAtZeroSteps() {
        val tracker = StepCounterTracker(targetSteps = 100)

        val state = tracker.start()

        assertEquals(StepCounterState.Tracking(stepsTaken = 0, targetSteps = 100), state)
        assertEquals(0f, (state as StepCounterState.Tracking).progress, 0.0001f)
    }

    @Test
    fun firstSensorReading_setsBaselineSoProgressStartsAtZero() {
        val tracker = StepCounterTracker(targetSteps = 100)
        tracker.start()

        // Even if the phone already counted 5,000 steps since boot, challenge starts at 0.
        val state = tracker.onSensorReading(5000f)

        assertEquals(StepCounterState.Tracking(stepsTaken = 0, targetSteps = 100), state)
    }

    @Test
    fun subsequentReadings_computeExactDeltaAndProgressFromBaseline() {
        val tracker = StepCounterTracker(targetSteps = 100)
        tracker.start()
        tracker.onSensorReading(5000f)

        val after25 = tracker.onSensorReading(5025f) as StepCounterState.Tracking
        assertEquals(25, after25.stepsTaken)
        assertEquals(0.25f, after25.progress, 0.0001f)

        val after60 = tracker.onSensorReading(5060f) as StepCounterState.Tracking
        assertEquals(60, after60.stepsTaken)
        assertEquals(0.60f, after60.progress, 0.0001f)
    }

    @Test
    fun duplicateReading_keepsStepDeltaUnchanged() {
        val tracker = StepCounterTracker(targetSteps = 100)
        tracker.start()
        tracker.onSensorReading(1200f)
        tracker.onSensorReading(1215f)

        val state = tracker.onSensorReading(1215f)

        assertEquals(StepCounterState.Tracking(stepsTaken = 15, targetSteps = 100), state)
    }

    @Test
    fun reachingExactTarget_transitionsToCompleted() {
        val tracker = StepCounterTracker(targetSteps = 100)
        tracker.start()
        tracker.onSensorReading(3000f)

        val state = tracker.onSensorReading(3100f)

        assertEquals(StepCounterState.Completed(targetSteps = 100), state)
        val completed = state as StepCounterState.Completed
        assertEquals(100, completed.stepsTaken)
        assertEquals(1f, completed.progress, 0.0001f)
    }

    @Test
    fun batchedSensorJumpPastTarget_completesAndCapsAtTargetSteps() {
        val tracker = StepCounterTracker(targetSteps = 100)
        tracker.start()
        tracker.onSensorReading(3000f)

        val state = tracker.onSensorReading(3145f)

        assertEquals(StepCounterState.Completed(targetSteps = 100), state)
        assertEquals(100, (state as StepCounterState.Completed).stepsTaken)
    }

    @Test
    fun readingsAfterCompletion_keepStateLockedInCompleted() {
        val tracker = StepCounterTracker(targetSteps = 100)
        tracker.start()
        tracker.onSensorReading(500f)
        tracker.onSensorReading(600f)

        // Further increments or even a reboot drop must not undo completion.
        assertEquals(StepCounterState.Completed(100), tracker.onSensorReading(650f))
        assertEquals(StepCounterState.Completed(100), tracker.onSensorReading(0f))
    }

    @Test
    fun rebootResetToZero_restartsProgressAtZeroAndNeverGoesNegative() {
        val tracker = StepCounterTracker(targetSteps = 100)
        tracker.start()
        tracker.onSensorReading(5000f)
        assertEquals(
            StepCounterState.Tracking(stepsTaken = 40, targetSteps = 100),
            tracker.onSensorReading(5040f)
        )

        // Device reboots: cumulative counter drops back to 0.
        val afterReboot = tracker.onSensorReading(0f) as StepCounterState.Tracking
        assertEquals(0, afterReboot.stepsTaken)
        assertTrue(afterReboot.stepsTaken >= 0)

        // Walking 30 steps after reboot counts cleanly from the new baseline.
        val afterNewSteps = tracker.onSensorReading(30f) as StepCounterState.Tracking
        assertEquals(30, afterNewSteps.stepsTaken)

        // Reaching 100 steps after reboot completes the challenge.
        assertEquals(StepCounterState.Completed(100), tracker.onSensorReading(100f))
    }

    @Test
    fun rebootResetToSmallNonZeroCounter_usesNewValueAsBaseline() {
        val tracker = StepCounterTracker(targetSteps = 50)
        tracker.start()
        tracker.onSensorReading(2000f)
        tracker.onSensorReading(2020f)

        // Rebooted and sensor already reported 12 steps before first event arrived.
        val afterReboot = tracker.onSensorReading(12f) as StepCounterState.Tracking
        assertEquals(0, afterReboot.stepsTaken)

        val progressAfterReboot = tracker.onSensorReading(37f) as StepCounterState.Tracking
        assertEquals(25, progressAfterReboot.stepsTaken)

        assertEquals(StepCounterState.Completed(50), tracker.onSensorReading(62f))
    }

    @Test
    fun malformedOrNegativeReadings_areIgnoredWithoutChangingState() {
        val tracker = StepCounterTracker(targetSteps = 100)
        tracker.start()
        tracker.onSensorReading(1000f)
        val expected = tracker.onSensorReading(1020f)

        assertEquals(expected, tracker.onSensorReading(-5f))
        assertEquals(expected, tracker.onSensorReading(Float.NaN))
        assertEquals(expected, tracker.onSensorReading(Float.POSITIVE_INFINITY))
        assertEquals(expected, tracker.onSensorReading(Float.NEGATIVE_INFINITY))
        assertEquals(expected, tracker.currentState())
    }

    @Test
    fun resetAndRestart_clearsBaselineAndStartsFreshSession() {
        val tracker = StepCounterTracker(targetSteps = 50)
        tracker.start()
        tracker.onSensorReading(1000f)
        tracker.onSensorReading(1050f)
        assertEquals(StepCounterState.Completed(50), tracker.currentState())

        assertEquals(StepCounterState.Idle, tracker.reset())

        tracker.start()
        assertEquals(
            StepCounterState.Tracking(stepsTaken = 0, targetSteps = 50),
            tracker.onSensorReading(1050f)
        )
        assertEquals(
            StepCounterState.Tracking(stepsTaken = 10, targetSteps = 50),
            tracker.onSensorReading(1060f)
        )
    }
}