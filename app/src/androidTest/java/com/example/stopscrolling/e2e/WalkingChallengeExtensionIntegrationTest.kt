package com.example.stopscrolling.e2e

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.stopscrolling.R
import com.example.stopscrolling.data.AppDatabase
import com.example.stopscrolling.data.LimitType
import com.example.stopscrolling.data.repository.RoomTimeExtensionRepository
import com.example.stopscrolling.pedometer.StepCounterSource
import com.example.stopscrolling.pedometer.StepCounterState
import com.example.stopscrolling.pedometer.StepCounterTracker
import com.example.stopscrolling.pedometer.WalkingChallengeConfig
import com.example.stopscrolling.ui.overlay.EXTENSION_MINUTES
import com.example.stopscrolling.ui.theme.StopScrollingTheme
import com.example.stopscrolling.ui.walkingchallenge.WalkingChallengeContainer
import com.example.stopscrolling.ui.walkingchallenge.WalkingChallengeViewModel
import com.example.stopscrolling.usage.GroupLimitState
import com.example.stopscrolling.usage.LimitAction
import com.example.stopscrolling.usage.LimitEvaluator
import com.example.stopscrolling.usage.LimitCheckResult
import com.example.stopscrolling.usage.RegulatedGroup
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.util.TimeZone

@RunWith(AndroidJUnit4::class)
class WalkingChallengeExtensionIntegrationTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val context =
        InstrumentationRegistry.getInstrumentation().targetContext

    private lateinit var database: AppDatabase
    private lateinit var repository: RoomTimeExtensionRepository

    private val nowMillis = 1_700_000_000_000L
    private val targetSteps = WalkingChallengeConfig.TARGET_STEPS
    private val baseline = 1000f

    private val group = RegulatedGroup(
        groupId = 1,
        packageNames = listOf("com.example.social"),
        name = "Social Media",
        timeLimitMinutes = 60,
        limitType = LimitType.SOFT
    )

    @Before
    fun setup() {
        database = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            AppDatabase::class.java
        ).build()

        repository = RoomTimeExtensionRepository(
            dao = database.timeExtensionDao(),
            timeZoneProvider = { TimeZone.getTimeZone("UTC") }
        )
    }

    @After
    fun teardown() {
        database.close()
    }

    // Simulates hardware readings while using the real step tracker.
    private class FakeStepCounterSource : StepCounterSource {

        private val _state =
            MutableStateFlow<StepCounterState>(StepCounterState.Idle)

        override val state: StateFlow<StepCounterState> =
            _state.asStateFlow()

        private var tracker: StepCounterTracker? = null

        override fun isStepCounterAvailable(): Boolean = true

        override fun start(targetSteps: Int) {
            tracker = StepCounterTracker(targetSteps)
            _state.value = tracker!!.start()
        }

        override fun stop() {
            tracker?.reset()
            tracker = null
            _state.value = StepCounterState.Idle
        }

        fun emitReading(cumulativeSteps: Float) {
            val activeTracker = tracker ?: return
            _state.value =
                activeTracker.onSensorReading(cumulativeSteps)
        }
    }

    private fun launchChallenge(
        source: FakeStepCounterSource,
        onCancel: () -> Unit = {}
    ) {
        val viewModel = WalkingChallengeViewModel(
            stepCounterSource = source,
            targetSteps = targetSteps
        )

        composeRule.setContent {
            StopScrollingTheme {
                WalkingChallengeContainer(
                    viewModel = viewModel,
                    onCancel = onCancel,
                    onCompleted = {
                        // Test-side wiring until US-20 is integrated
                        // into the production overlay.
                        runBlocking {
                            repository.grantExtension(
                                groupId = group.groupId,
                                minutes = EXTENSION_MINUTES,
                                nowMillis = nowMillis
                            )
                        }
                    }
                )
            }
        }

        composeRule.waitForIdle()
    }

    private fun savedMinutes(): Int = runBlocking {
        repository.extraMinutesOnDay(
            groupId = group.groupId,
            nowMillis = nowMillis
        )
    }

    private fun evaluate(usedMinutes: Int): LimitCheckResult {
        return LimitEvaluator.evaluate(
            listOf(
                GroupLimitState(
                    group = group,
                    usedMillis = usedMinutes * 60_000L,
                    extraMinutes = savedMinutes()
                )
            )
        )
    }

    private fun emitSteps(
        source: FakeStepCounterSource,
        steps: Int
    ) {
        composeRule.runOnIdle {
            source.emitReading(baseline + steps)
        }

        composeRule.waitForIdle()
    }

    private fun assertStepsDisplayed(steps: Int) {
        composeRule.onNodeWithText(
            context.getString(
                R.string.walking_challenge_steps_progress,
                steps,
                targetSteps
            )
        ).assertIsDisplayed()
    }

    @Test
    fun walkingChallenge_completionUnlocksExtraTime() {
        val source = FakeStepCounterSource()

        launchChallenge(source)

        emitSteps(source, 0)
        assertStepsDisplayed(0)
        assertEquals(0, savedMinutes())

        assertEquals(
            LimitAction.SHOW_SOFT,
            evaluate(65).decision?.action
        )

        emitSteps(source, targetSteps / 2)
        assertStepsDisplayed(targetSteps / 2)
        assertEquals(0, savedMinutes())

        emitSteps(source, targetSteps - 1)
        assertStepsDisplayed(targetSteps - 1)
        assertEquals(0, savedMinutes())

        assertEquals(
            LimitAction.SHOW_SOFT,
            evaluate(65).decision?.action
        )

        emitSteps(source, targetSteps)

        composeRule.onNodeWithTag(
            "walking_challenge_completed"
        ).assertIsDisplayed()

        assertEquals(
            EXTENSION_MINUTES,
            savedMinutes()
        )

        // The original 60-minute limit is now extended.
        assertNull(evaluate(65).decision)

        // The overlay returns once the extended limit is reached.
        assertEquals(
            LimitAction.SHOW_SOFT,
            evaluate(60 + EXTENSION_MINUTES).decision?.action
        )
    }

    @Test
    fun walkingChallenge_completionDoesNotGrantDuplicateExtension() {
        val source = FakeStepCounterSource()

        launchChallenge(source)

        emitSteps(source, 0)
        emitSteps(source, targetSteps)

        assertEquals(
            EXTENSION_MINUTES,
            savedMinutes()
        )

        // Additional readings must not grant another extension.
        emitSteps(source, targetSteps + 10)
        emitSteps(source, targetSteps + 50)
        emitSteps(source, targetSteps + 100)

        assertEquals(
            EXTENSION_MINUTES,
            savedMinutes()
        )
    }

    @Test
    fun walkingChallenge_cancelDoesNotGrantExtension() {
        val source = FakeStepCounterSource()
        var cancelled = false

        launchChallenge(
            source = source,
            onCancel = { cancelled = true }
        )

        emitSteps(source, 0)
        emitSteps(source, targetSteps / 2)

        assertEquals(0, savedMinutes())

        composeRule.onNodeWithTag(
            "walking_challenge_cancel_button"
        ).performClick()

        composeRule.runOnIdle {
            assertTrue(cancelled)
            assertEquals(
                StepCounterState.Idle,
                source.state.value
            )
        }

        // Readings after cancellation must not grant time.
        emitSteps(source, targetSteps)

        assertEquals(0, savedMinutes())

        assertEquals(
            LimitAction.SHOW_SOFT,
            evaluate(65).decision?.action
        )
    }
}