package com.example.stopscrolling.ui.walkingchallenge

import androidx.compose.ui.test.assertContentDescriptionContains
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.stopscrolling.R
import com.example.stopscrolling.pedometer.StepCounterSource
import com.example.stopscrolling.pedometer.StepCounterState
import com.example.stopscrolling.ui.theme.StopScrollingTheme
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class WalkingChallengeScreenTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun trackingState_displaysLiveProgressAndCancelButton() {
        composeRule.setContent {
            StopScrollingTheme {
                WalkingChallengeScreen(
                    state = WalkingChallengeUiState(
                        stepsTaken = 35,
                        targetSteps = 100,
                        progress = 0.35f,
                        isTracking = true
                    ),
                    onCancel = {}
                )
            }
        }

        composeRule
            .onNodeWithTag(WALKING_CHALLENGE_STEPS_TEXT_TAG)
            .assertIsDisplayed()
        composeRule
            .onNodeWithText(context.getString(R.string.walking_challenge_steps_progress, 35, 100))
            .assertIsDisplayed()
        composeRule
            .onNodeWithTag(WALKING_CHALLENGE_PROGRESS_BAR_TAG)
            .assertIsDisplayed()
            .assertContentDescriptionContains(
                context.getString(R.string.walking_challenge_progress_description, 35, 100, 35)
            )
        composeRule
            .onNodeWithTag(WALKING_CHALLENGE_CANCEL_BUTTON_TAG)
            .assertIsDisplayed()
    }

    @Test
    fun cancelButton_invokesOnCancelCallback() {
        var cancelled = false

        composeRule.setContent {
            StopScrollingTheme {
                WalkingChallengeScreen(
                    state = WalkingChallengeUiState(
                        stepsTaken = 10,
                        targetSteps = 100,
                        progress = 0.1f,
                        isTracking = true
                    ),
                    onCancel = { cancelled = true }
                )
            }
        }

        composeRule.onNodeWithTag(WALKING_CHALLENGE_CANCEL_BUTTON_TAG).performClick()

        assertTrue(cancelled)
    }

    @Test
    fun completedState_showsGoalReachedAndHidesCancelButton() {
        composeRule.setContent {
            StopScrollingTheme {
                WalkingChallengeScreen(
                    state = WalkingChallengeUiState(
                        stepsTaken = 100,
                        targetSteps = 100,
                        progress = 1f,
                        isCompleted = true
                    ),
                    onCancel = {}
                )
            }
        }

        composeRule.onNodeWithTag(WALKING_CHALLENGE_COMPLETED_TAG).assertIsDisplayed()
        composeRule
            .onNodeWithText(context.getString(R.string.walking_challenge_steps_progress, 100, 100))
            .assertIsDisplayed()
        composeRule.onNodeWithTag(WALKING_CHALLENGE_CANCEL_BUTTON_TAG).assertDoesNotExist()
    }

    @Test
    fun sensorUnavailableState_showsFallbackAndBackButtonCallsOnCancel() {
        var backClicked = false

        composeRule.setContent {
            StopScrollingTheme {
                WalkingChallengeScreen(
                    state = WalkingChallengeUiState(
                        targetSteps = 100,
                        isSensorUnavailable = true
                    ),
                    onCancel = { backClicked = true }
                )
            }
        }

        composeRule.onNodeWithTag(WALKING_CHALLENGE_UNAVAILABLE_TAG).assertIsDisplayed()
        composeRule
            .onNodeWithText(context.getString(R.string.walking_challenge_sensor_unavailable_title))
            .assertIsDisplayed()
        composeRule.onNodeWithTag(WALKING_CHALLENGE_CANCEL_BUTTON_TAG).performClick()

        assertTrue(backClicked)
    }

    @Test
    fun container_updatesLiveProgressAndCallsOnCompletedOnlyOnce() {
        val fakeSource = FakeStepCounterSource()
        val viewModel = WalkingChallengeViewModel(
            stepCounterSource = fakeSource,
            targetSteps = 100
        )
        var completedCount = 0

        composeRule.setContent {
            StopScrollingTheme {
                WalkingChallengeContainer(
                    viewModel = viewModel,
                    onCancel = {},
                    onCompleted = { completedCount++ }
                )
            }
        }

        composeRule.waitForIdle()
        assertEquals(1, fakeSource.startCalls)

        fakeSource.emit(StepCounterState.Tracking(stepsTaken = 50, targetSteps = 100))
        composeRule
            .onNodeWithText(context.getString(R.string.walking_challenge_steps_progress, 50, 100))
            .assertIsDisplayed()
        assertEquals(0, completedCount)

        fakeSource.emit(StepCounterState.Completed(targetSteps = 100))
        composeRule.waitForIdle()
        assertEquals(1, completedCount)

        fakeSource.emit(StepCounterState.Completed(targetSteps = 100))
        composeRule.waitForIdle()
        assertEquals(1, completedCount)
    }

    private class FakeStepCounterSource : StepCounterSource {
        private val _state = MutableStateFlow<StepCounterState>(StepCounterState.Idle)
        override val state: StateFlow<StepCounterState> = _state.asStateFlow()

        var startCalls: Int = 0
            private set

        override fun isStepCounterAvailable(): Boolean = true

        override fun start(targetSteps: Int) {
            startCalls++
            _state.value = StepCounterState.Tracking(stepsTaken = 0, targetSteps = targetSteps)
        }

        override fun stop() {
            _state.value = StepCounterState.Idle
        }

        fun emit(newState: StepCounterState) {
            _state.value = newState
        }
    }
}