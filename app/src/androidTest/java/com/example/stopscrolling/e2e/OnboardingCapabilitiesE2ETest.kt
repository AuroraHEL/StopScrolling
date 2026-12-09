package com.example.stopscrolling.e2e

import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.stopscrolling.R
import com.example.stopscrolling.challenge.ChallengeRegistry
import com.example.stopscrolling.challenge.ChallengeType
import com.example.stopscrolling.data.CapabilityPreferences
import com.example.stopscrolling.data.LimitType
import com.example.stopscrolling.data.repository.CapabilityPreferencesRepository
import com.example.stopscrolling.ui.onboarding.CAPABILITY_MATH_SWITCH_TAG
import com.example.stopscrolling.ui.onboarding.CAPABILITY_WALK_SWITCH_TAG
import com.example.stopscrolling.ui.onboarding.CapabilitySelectionScreen
import com.example.stopscrolling.ui.onboarding.CapabilitySelectionViewModel
import com.example.stopscrolling.ui.overlay.OverlayContent
import com.example.stopscrolling.ui.overlay.OverlayRequest
import com.example.stopscrolling.ui.theme.StopScrollingTheme
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class OnboardingCapabilitiesE2ETest {

    @get:Rule
    val composeRule = createComposeRule()

    private val context =
        InstrumentationRegistry.getInstrumentation().targetContext

    private class FakeCapabilityRepository :
        CapabilityPreferencesRepository {

        override val preferences =
            MutableStateFlow(CapabilityPreferences())

        override val isOnboardingCompleted =
            MutableStateFlow(false)

        override val isTutorialCompleted =
            MutableStateFlow(false)

        override suspend fun updatePreferences(
            preferences: CapabilityPreferences
        ) {
            this.preferences.value = preferences
        }

        override suspend fun completeOnboarding(
            preferences: CapabilityPreferences
        ) {
            this.preferences.value = preferences
            isOnboardingCompleted.value = true
        }

        override suspend fun completeTutorial() {
            isTutorialCompleted.value = true
        }
    }

    private fun launchFlow(
        repository: FakeCapabilityRepository
    ) {
        val viewModel =
            CapabilitySelectionViewModel(repository)

        composeRule.setContent {
            var onboardingCompleted by remember {
                mutableStateOf(false)
            }

            StopScrollingTheme {
                if (!onboardingCompleted) {
                    CapabilitySelectionScreen(
                        viewModel = viewModel,
                        onCompleted = {
                            onboardingCompleted = true
                        }
                    )
                } else {
                    OverlayContent(
                        request = OverlayRequest(
                            groupId = 1,
                            groupName = "Social Media",
                            limitType = LimitType.SOFT,
                            usedMinutes = 65,
                            limitMinutes = 60
                        ),
                        onGoHome = {},
                        onExtensionGranted = {},
                        availableChallenges =
                            ChallengeRegistry.availableChallenges(
                                preferences = repository.preferences.value
                            ),
                        challengeContent = { type, _, _ ->
                            when (type) {
                                ChallengeType.MATH ->
                                    Text("Test Math Challenge")

                                ChallengeType.WALKING ->
                                    Text("Test Walking Challenge")
                            }
                        }
                    )
                }
            }
        }

        composeRule.waitUntil(timeoutMillis = 5000) {
            composeRule.onAllNodesWithText(
                context.getString(R.string.capability_continue)
            ).fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun extensionLabel(): String {
        return context.resources.getQuantityString(
            R.plurals.overlay_soft_extend,
            15,
            15
        )
    }

    @Test
    fun onboarding_mathOnly_opensMathChallenge() {
        val repository = FakeCapabilityRepository()

        launchFlow(repository)

        // Disable walking, leaving math enabled.
        composeRule.onNodeWithTag(CAPABILITY_WALK_SWITCH_TAG)
            .performScrollTo()
            .performClick()
            .assertIsOff()

        composeRule.onNodeWithText(
            context.getString(R.string.capability_continue)
        ).performScrollTo().performClick()

        composeRule.waitUntil(timeoutMillis = 5000) {
            repository.isOnboardingCompleted.value
        }

        composeRule.runOnIdle {
            assertFalse(repository.preferences.value.canWalk)
            assertTrue(
                repository.preferences.value.canDoMentalArithmetic
            )
            assertTrue(repository.isOnboardingCompleted.value)
        }

        // Request more time from the soft limit overlay.
        composeRule.onNodeWithText(extensionLabel())
            .performClick()

        // Math is the only available challenge.
        composeRule.onNodeWithText("Test Math Challenge")
            .assertIsDisplayed()

        composeRule.onNodeWithText("Test Walking Challenge")
            .assertDoesNotExist()

        composeRule.onNodeWithText(
            context.getString(R.string.challenge_choice_title)
        ).assertDoesNotExist()
    }

    @Test
    fun onboarding_cannotDisableLastEnabledChallenge() {
        val repository = FakeCapabilityRepository()

        launchFlow(repository)

        // Disable walking.
        composeRule.onNodeWithTag(CAPABILITY_WALK_SWITCH_TAG)
            .performScrollTo()
            .performClick()
            .assertIsOff()

        // Attempt to disable the remaining math challenge.
        composeRule.onNodeWithTag(CAPABILITY_MATH_SWITCH_TAG)
            .performScrollTo()
            .performClick()
            .assertIsOn()

        // The last challenge must remain enabled.
        composeRule.onNodeWithText(
            context.getString(R.string.capability_at_least_one)
        ).performScrollTo().assertIsDisplayed()

        composeRule.onNodeWithText(
            context.getString(R.string.capability_continue)
        ).performScrollTo().performClick()

        composeRule.waitUntil(timeoutMillis = 5000) {
            repository.isOnboardingCompleted.value
        }

        composeRule.runOnIdle {
            assertFalse(repository.preferences.value.canWalk)
            assertTrue(
                repository.preferences.value.canDoMentalArithmetic
            )
        }

        composeRule.onNodeWithText(extensionLabel())
            .performClick()

        composeRule.onNodeWithText("Test Math Challenge")
            .assertIsDisplayed()
    }
}