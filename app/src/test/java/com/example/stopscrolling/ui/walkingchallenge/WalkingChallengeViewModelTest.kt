package com.example.stopscrolling.ui.walkingchallenge

import com.example.stopscrolling.pedometer.StepCounterSource
import com.example.stopscrolling.pedometer.StepCounterState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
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

@OptIn(ExperimentalCoroutinesApi::class)
class WalkingChallengeViewModelTest {

    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun teardown() {
        Dispatchers.resetMain()
    }

    @Test
    fun startChallenge_startsSourceAndEmitsLiveProgressUpdates() = runTest(testDispatcher) {
        val fakeSource = FakeStepCounterSource()
        val viewModel = WalkingChallengeViewModel(
            stepCounterSource = fakeSource,
            targetSteps = 100
        )

        viewModel.startChallenge()
        advanceUntilIdle()

        assertEquals(1, fakeSource.startCalls)
        assertTrue(viewModel.uiState.value.isTracking)
        assertEquals(0, viewModel.uiState.value.stepsTaken)
        assertEquals(100, viewModel.uiState.value.remainingSteps)

        fakeSource.emit(StepCounterState.Tracking(stepsTaken = 45, targetSteps = 100))
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals(45, state.stepsTaken)
        assertEquals(55, state.remainingSteps)
        assertEquals(0.45f, state.progress, 0.0001f)
        assertEquals(45, state.progressPercent)
        assertFalse(state.isCompleted)
        assertFalse(state.isSensorUnavailable)
    }

    @Test
    fun missingSensorFallback_setsSensorUnavailableUiState() = runTest(testDispatcher) {
        val fakeSource = FakeStepCounterSource(sensorAvailable = false)
        val viewModel = WalkingChallengeViewModel(
            stepCounterSource = fakeSource,
            targetSteps = 100
        )

        viewModel.startChallenge()
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertTrue(state.isSensorUnavailable)
        assertFalse(state.isTracking)
        assertFalse(state.isCompleted)
        assertFalse(viewModel.consumeCompletionIfNeeded())
    }

    @Test
    fun consumeCompletionIfNeeded_returnsTrueOnlyOncePerCompletedChallenge() = runTest(testDispatcher) {
        val fakeSource = FakeStepCounterSource()
        val viewModel = WalkingChallengeViewModel(
            stepCounterSource = fakeSource,
            targetSteps = 100
        )

        viewModel.startChallenge()
        advanceUntilIdle()
        assertFalse(viewModel.consumeCompletionIfNeeded())

        fakeSource.emit(StepCounterState.Completed(targetSteps = 100))
        advanceUntilIdle()

        val completedState = viewModel.uiState.value
        assertTrue(completedState.isCompleted)
        assertEquals(100, completedState.stepsTaken)
        assertEquals(0, completedState.remainingSteps)
        assertEquals(1f, completedState.progress, 0.0001f)

        assertTrue(viewModel.consumeCompletionIfNeeded())
        assertFalse(viewModel.consumeCompletionIfNeeded())
    }

    @Test
    fun cancelChallenge_stopsSourceAndResetsCompletionGuardForNextSession() = runTest(testDispatcher) {
        val fakeSource = FakeStepCounterSource()
        val viewModel = WalkingChallengeViewModel(
            stepCounterSource = fakeSource,
            targetSteps = 50
        )

        viewModel.startChallenge()
        fakeSource.emit(StepCounterState.Completed(targetSteps = 50))
        advanceUntilIdle()
        assertTrue(viewModel.consumeCompletionIfNeeded())

        viewModel.cancelChallenge()
        advanceUntilIdle()

        assertEquals(1, fakeSource.stopCalls)
        assertFalse(viewModel.uiState.value.isTracking)
        assertFalse(viewModel.uiState.value.isCompleted)

        // Starting a fresh session allows completion to be consumed once again.
        viewModel.startChallenge()
        fakeSource.emit(StepCounterState.Completed(targetSteps = 50))
        advanceUntilIdle()
        assertTrue(viewModel.consumeCompletionIfNeeded())
        assertFalse(viewModel.consumeCompletionIfNeeded())
    }

    private class FakeStepCounterSource(
        private val sensorAvailable: Boolean = true
    ) : StepCounterSource {
        private val _state = MutableStateFlow<StepCounterState>(StepCounterState.Idle)
        override val state: StateFlow<StepCounterState> = _state.asStateFlow()

        var startCalls: Int = 0
            private set
        var stopCalls: Int = 0
            private set

        override fun isStepCounterAvailable(): Boolean = sensorAvailable

        override fun start(targetSteps: Int) {
            startCalls++
            _state.value = if (sensorAvailable) {
                StepCounterState.Tracking(stepsTaken = 0, targetSteps = targetSteps)
            } else {
                StepCounterState.SensorUnavailable
            }
        }

        override fun stop() {
            stopCalls++
            _state.value = StepCounterState.Idle
        }

        fun emit(newState: StepCounterState) {
            _state.value = newState
        }
    }

    @Test
    fun toUiState_mapsAllStepCounterStatesAccurately() {
        val idle = StepCounterState.Idle.toUiState(defaultTargetSteps = 100)
        assertEquals(0, idle.stepsTaken)
        assertEquals(100, idle.targetSteps)
        assertEquals(0f, idle.progress, 0.0001f)
        assertFalse(idle.isTracking)
        assertFalse(idle.isCompleted)
        assertFalse(idle.isSensorUnavailable)

        val tracking = StepCounterState.Tracking(stepsTaken = 30, targetSteps = 100).toUiState()
        assertEquals(30, tracking.stepsTaken)
        assertEquals(70, tracking.remainingSteps)
        assertEquals(30, tracking.progressPercent)
        assertTrue(tracking.isTracking)
        assertFalse(tracking.isCompleted)
        assertFalse(tracking.isSensorUnavailable)

        val completed = StepCounterState.Completed(targetSteps = 100).toUiState()
        assertEquals(100, completed.stepsTaken)
        assertEquals(0, completed.remainingSteps)
        assertEquals(100, completed.progressPercent)
        assertFalse(completed.isTracking)
        assertTrue(completed.isCompleted)
        assertFalse(completed.isSensorUnavailable)

        val unavailable = StepCounterState.SensorUnavailable.toUiState(defaultTargetSteps = 100)
        assertEquals(0, unavailable.stepsTaken)
        assertEquals(100, unavailable.targetSteps)
        assertFalse(unavailable.isTracking)
        assertFalse(unavailable.isCompleted)
        assertTrue(unavailable.isSensorUnavailable)
    }

    @Test
    fun uiStateComputedProperties_clampRemainingStepsAndProgressPercent() {
        val overTarget = WalkingChallengeUiState(
            stepsTaken = 120,
            targetSteps = 100,
            progress = 1.5f
        )
        assertEquals(0, overTarget.remainingSteps)
        assertEquals(100, overTarget.progressPercent)

        val negativeProgress = WalkingChallengeUiState(
            stepsTaken = 0,
            targetSteps = 100,
            progress = -0.25f
        )
        assertEquals(100, negativeProgress.remainingSteps)
        assertEquals(0, negativeProgress.progressPercent)
    }
}