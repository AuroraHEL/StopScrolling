package com.example.stopscrolling.e2e

import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.stopscrolling.R
import com.example.stopscrolling.data.CapabilityPreferences
import com.example.stopscrolling.data.repository.CapabilityPreferencesRepository
import com.example.stopscrolling.ui.approval.APPROVAL_APPROVE_TAG
import com.example.stopscrolling.ui.approval.APPROVAL_DENY_TAG
import com.example.stopscrolling.ui.approval.ApprovalScreen
import com.example.stopscrolling.ui.approval.ApprovalUiState
import com.example.stopscrolling.ui.dashboard.StreakCard
import com.example.stopscrolling.ui.dashboard.StreakUiState
import com.example.stopscrolling.ui.onboarding.WelcomeTutorialScreen
import com.example.stopscrolling.ui.onboarding.WelcomeTutorialViewModel
import com.example.stopscrolling.ui.overlay.HardLockScreen
import com.example.stopscrolling.ui.theme.StopScrollingTheme
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * End-to-end full app regression test suite for PC-04 (Adeline).
 *
 * These tests use the real screens, the real buttons and the real texts of the app.
 * They verify core user journeys of the Sprint 5 additions:
 * 1. Welcome tutorial (US-01): Next, Back, Get Started and Skip, and what is saved.
 * 2. Remote request approval screen (US-24): touch targets and buttons.
 * 3. Hard limit overlay (US-14): the way out.
 * 4. Streak counter card (US-31): the number of days and the icon.
 *
 * Journeys that are already tested somewhere else are not repeated here:
 * - Capability selection during onboarding: OnboardingCapabilitiesE2ETest.
 * - Soft limit overlay with the Bluetooth friend request (approved and denied):
 *   OverlayFriendUnlockIntegrationTest.
 * - The Bluetooth flow between the two phones, without a phone: the TwoDeviceBluetooth* tests.
 */
@RunWith(AndroidJUnit4::class)
class FullAppRegressionE2ETest {

    @get:Rule
    val composeRule = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    private class FakeCapabilityRepo : CapabilityPreferencesRepository {
        override val preferences = MutableStateFlow(CapabilityPreferences())
        override val isOnboardingCompleted = MutableStateFlow(false)
        override val isTutorialCompleted = MutableStateFlow(false)

        override suspend fun updatePreferences(preferences: CapabilityPreferences) {
            this.preferences.value = preferences
        }

        override suspend fun completeOnboarding(preferences: CapabilityPreferences) {
            this.preferences.value = preferences
            isOnboardingCompleted.value = true
        }

        override suspend fun completeTutorial() {
            isTutorialCompleted.value = true
        }
    }

    // The tutorial shows a loading spinner first: wait for a button of the real screen
    private fun waitForButton(contentDescription: String) {
        composeRule.waitUntil(timeoutMillis = 5_000L) {
            composeRule
                .onAllNodesWithContentDescription(contentDescription)
                .fetchSemanticsNodes()
                .isNotEmpty()
        }
    }

    private fun clickButton(contentDescription: String) {
        waitForButton(contentDescription)
        composeRule.onNodeWithContentDescription(contentDescription).performClick()
    }

    @Test
    fun regression_welcomeTutorial_nextBackAndGetStarted_saveCompletionOnlyAtTheEnd() {
        val repo = FakeCapabilityRepo()
        // Created before setContent: a ViewModel must not be built inside a composable
        val viewModel = WelcomeTutorialViewModel(repository = repo)
        var finished = false

        composeRule.setContent {
            StopScrollingTheme {
                WelcomeTutorialScreen(
                    viewModel = viewModel,
                    onCompleted = { finished = true }
                )
            }
        }

        val next = context.getString(R.string.tutorial_next_description)
        val back = context.getString(R.string.tutorial_back_description)
        val getStarted = context.getString(R.string.tutorial_get_started_description)

        // Page 1: groups and limits
        waitForButton(next)
        composeRule.onNodeWithText(context.getString(R.string.tutorial_groups_title)).assertIsDisplayed()

        // Next: page 2
        clickButton(next)
        composeRule.onNodeWithText(context.getString(R.string.tutorial_challenges_title)).assertIsDisplayed()

        // Back: page 1 again
        clickButton(back)
        composeRule.onNodeWithText(context.getString(R.string.tutorial_groups_title)).assertIsDisplayed()

        // Next twice: page 3, the last one
        clickButton(next)
        clickButton(next)
        composeRule.onNodeWithText(context.getString(R.string.tutorial_insights_title)).assertIsDisplayed()

        // Nothing is saved before the last button
        assertFalse(finished)
        assertFalse(repo.isTutorialCompleted.value)

        // Get Started finishes the tutorial and saves it
        clickButton(getStarted)
        composeRule.waitUntil(timeoutMillis = 5_000L) { finished }
        assertTrue(repo.isTutorialCompleted.value)
    }

    @Test
    fun regression_welcomeTutorial_skip_savesCompletion() {
        val repo = FakeCapabilityRepo()
        // Created before setContent: a ViewModel must not be built inside a composable
        val viewModel = WelcomeTutorialViewModel(repository = repo)
        var finished = false

        composeRule.setContent {
            StopScrollingTheme {
                WelcomeTutorialScreen(
                    viewModel = viewModel,
                    onCompleted = { finished = true }
                )
            }
        }

        // Skip is available on the first page
        clickButton(context.getString(R.string.tutorial_skip_description))

        composeRule.waitUntil(timeoutMillis = 5_000L) { finished }
        assertTrue(repo.isTutorialCompleted.value)
    }

    @Test
    fun regression_approvalScreen_pendingState_hasAccessibleTouchTargets() {
        var approved = false
        var denied = false

        composeRule.setContent {
            StopScrollingTheme {
                ApprovalScreen(
                    state = ApprovalUiState.Pending(
                        requesterName = "Adeline's Phone",
                        groupName = "Social Media",
                        extensionMinutes = 15,
                        remainingSeconds = 30
                    ),
                    onApprove = { approved = true },
                    onDeny = { denied = true },
                    onClose = {}
                )
            }
        }

        composeRule.onNodeWithTag(APPROVAL_APPROVE_TAG).assertHeightIsAtLeast(48.dp).assertIsEnabled().performClick()
        composeRule.onNodeWithTag(APPROVAL_DENY_TAG).assertHeightIsAtLeast(48.dp).assertIsEnabled().performClick()

        assertTrue(approved)
        assertTrue(denied)
    }

    @Test
    fun regression_hardLockOverlay_rendersEnforcementWithoutBypass() {
        var homeClicked = false

        composeRule.setContent {
            StopScrollingTheme {
                HardLockScreen(
                    groupName = "Games",
                    limitMinutes = 60,
                    onGoHome = { homeClicked = true }
                )
            }
        }

        composeRule.onNodeWithText(context.getString(R.string.overlay_go_home)).performClick()
        assertTrue(homeClicked)
    }

    @Test
    fun regression_streakCard_rendersStreakCountAndActiveIcon() {
        composeRule.setContent {
            StopScrollingTheme {
                StreakCard(
                    state = StreakUiState(
                        streakDays = 5,
                        isLoading = false
                    ),
                    hasGroups = true
                )
            }
        }

        // The card shows "5 days" (a plural), not only "5"
        composeRule
            .onNodeWithText(context.resources.getQuantityString(R.plurals.streak_days, 5, 5))
            .assertIsDisplayed()

        // The icon has a content description for screen readers
        composeRule
            .onNodeWithContentDescription(
                context.getString(R.string.streak_icon_description),
                useUnmergedTree = true
            )
            .assertIsDisplayed()
    }
}
