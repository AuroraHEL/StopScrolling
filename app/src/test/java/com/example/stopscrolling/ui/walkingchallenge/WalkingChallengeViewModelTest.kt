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
}