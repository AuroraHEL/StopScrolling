package com.example.stopscrolling.ui.onboarding

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.junit4.accessibility.enableAccessibilityChecks
import androidx.test.filters.SdkSuppress
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.stopscrolling.R
import com.example.stopscrolling.data.CapabilityPreferences
import com.example.stopscrolling.data.repository.CapabilityPreferencesRepository
import com.example.stopscrolling.ui.theme.StopScrollingTheme
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class WelcomeTutorialScreenTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val context =
        InstrumentationRegistry.getInstrumentation().targetContext

    private fun text(resId: Int): String =
        context.getString(resId)

    private fun launchTutorial(
        repository: FakeTutorialRepository,
        onCompleted: () -> Unit = {}
    ) {
        val viewModel = WelcomeTutorialViewModel(repository)

        composeRule.setContent {
            StopScrollingTheme {
                WelcomeTutorialScreen(
                    viewModel = viewModel,
                    onCompleted = onCompleted
                )
            }
        }

        composeRule.waitUntil(timeoutMillis = 5_000) {
            !viewModel.uiState.value.isLoading
        }
    }

    private fun assertPage(
        titleRes: Int,
        pageNumber: Int
    ) {
        composeRule
            .onNodeWithText(text(titleRes))
            .performScrollTo()
            .assertIsDisplayed()

        composeRule
            .onNodeWithContentDescription(
                context.getString(
                    R.string.tutorial_progress_description,
                    pageNumber,
                    3
                )
            )
            .performScrollTo()
            .assertIsDisplayed()
    }

    private fun clickNext() {
        composeRule
            .onNodeWithContentDescription(
                text(R.string.tutorial_next_description)
            )
            .performScrollTo()
            .performClick()
    }

    // First-time users see the first tutorial page.
    @Test
    fun firstTimeUser_showsFirstPage() {
        val repository = FakeTutorialRepository()

        launchTutorial(repository)

        assertPage(
            R.string.tutorial_groups_title,
            1
        )

        composeRule
            .onNodeWithContentDescription(
                text(R.string.tutorial_back_description)
            )
            .assertIsNotEnabled()

        composeRule
            .onNodeWithContentDescription(
                text(R.string.tutorial_next_description)
            )
            .assertIsEnabled()

        composeRule
            .onNodeWithContentDescription(
                text(R.string.tutorial_skip_description)
            )
            .assertIsEnabled()
    }

    // Next moves through all three tutorial pages.
    @Test
    fun nextButton_movesThroughAllPages() {
        launchTutorial(FakeTutorialRepository())

        assertPage(
            R.string.tutorial_groups_title,
            1
        )

        clickNext()

        assertPage(
            R.string.tutorial_challenges_title,
            2
        )

        clickNext()

        assertPage(
            R.string.tutorial_insights_title,
            3
        )

        composeRule
            .onNodeWithContentDescription(
                text(R.string.tutorial_get_started_description)
            )
            .performScrollTo()
            .assertIsDisplayed()
            .assertIsEnabled()
    }

    // Back returns to the previous page.
    @Test
    fun backButton_returnsToPreviousPage() {
        launchTutorial(FakeTutorialRepository())

        clickNext()

        assertPage(
            R.string.tutorial_challenges_title,
            2
        )

        composeRule
            .onNodeWithContentDescription(
                text(R.string.tutorial_back_description)
            )
            .performScrollTo()
            .assertIsEnabled()
            .performClick()

        assertPage(
            R.string.tutorial_groups_title,
            1
        )

        composeRule
            .onNodeWithContentDescription(
                text(R.string.tutorial_back_description)
            )
            .assertIsNotEnabled()
    }

    // Get Started saves completion and invokes the callback.
    @Test
    fun getStarted_completesTutorial() {
        val repository = FakeTutorialRepository()
        var completionCount = 0

        launchTutorial(repository) {
            completionCount++
        }

        clickNext()
        clickNext()

        composeRule
            .onNodeWithContentDescription(
                text(R.string.tutorial_get_started_description)
            )
            .performScrollTo()
            .performClick()

        composeRule.waitUntil(timeoutMillis = 5_000) {
            repository.isTutorialCompleted.value
        }

        composeRule.runOnIdle {
            assertTrue(repository.isTutorialCompleted.value)
            assertEquals(1, completionCount)
            assertEquals(1, repository.completeTutorialCalls)
        }
    }

    // Skip saves completion without visiting every page.
    @Test
    fun skipButton_completesTutorial() {
        val repository = FakeTutorialRepository()
        var completionCount = 0

        launchTutorial(repository) {
            completionCount++
        }

        composeRule
            .onNodeWithContentDescription(
                text(R.string.tutorial_skip_description)
            )
            .performScrollTo()
            .performClick()

        composeRule.waitUntil(timeoutMillis = 5_000) {
            repository.isTutorialCompleted.value
        }

        composeRule.runOnIdle {
            assertTrue(repository.isTutorialCompleted.value)
            assertEquals(1, completionCount)
            assertEquals(1, repository.completeTutorialCalls)
        }
    }

    // Returning users bypass the tutorial.
    @Test
    fun returningUser_doesNotSeeTutorialAgain() {
        val repository = FakeTutorialRepository(
            tutorialCompleted = true
        )

        var completionCount = 0

        launchTutorial(repository) {
            completionCount++
        }

        composeRule.runOnIdle {
            assertEquals(1, completionCount)
            assertEquals(0, repository.completeTutorialCalls)
        }

        composeRule
            .onNodeWithText(
                text(R.string.tutorial_groups_title)
            )
            .assertDoesNotExist()
    }

    // Tutorial titles expose heading semantics.
    @Test
    fun tutorialTitles_haveHeadingSemantics() {
        launchTutorial(FakeTutorialRepository())

        composeRule
            .onNodeWithText(
                text(R.string.tutorial_groups_title)
            )
            .assert(
                SemanticsMatcher.keyIsDefined(
                    SemanticsProperties.Heading
                )
            )

        clickNext()

        composeRule
            .onNodeWithText(
                text(R.string.tutorial_challenges_title)
            )
            .assert(
                SemanticsMatcher.keyIsDefined(
                    SemanticsProperties.Heading
                )
            )

        clickNext()

        composeRule
            .onNodeWithText(
                text(R.string.tutorial_insights_title)
            )
            .assert(
                SemanticsMatcher.keyIsDefined(
                    SemanticsProperties.Heading
                )
            )
    }

    // Navigation buttons expose accessible labels.
    @Test
    fun navigationButtons_haveAccessibleLabels() {
        launchTutorial(FakeTutorialRepository())

        composeRule
            .onNodeWithContentDescription(
                text(R.string.tutorial_skip_description)
            )
            .assertHasClickAction()

        composeRule
            .onNodeWithContentDescription(
                text(R.string.tutorial_next_description)
            )
            .assertHasClickAction()

        clickNext()

        composeRule
            .onNodeWithContentDescription(
                text(R.string.tutorial_back_description)
            )
            .assertHasClickAction()
            .assertIsEnabled()

        clickNext()

        composeRule
            .onNodeWithContentDescription(
                text(R.string.tutorial_get_started_description)
            )
            .assertHasClickAction()
    }

    // Run Android Accessibility Test Framework checks on all three pages.
    @OptIn(ExperimentalTestApi::class)
    @SdkSuppress(minSdkVersion = 34)
    @Test
    fun tutorialPages_passAutomatedAccessibilityChecks() {
        composeRule.enableAccessibilityChecks()
        launchTutorial(FakeTutorialRepository())

        assertPage(R.string.tutorial_groups_title, 1)
        clickNext()

        assertPage(R.string.tutorial_challenges_title, 2)
        clickNext()

        assertPage(R.string.tutorial_insights_title, 3)
        composeRule
            .onNodeWithContentDescription(
                text(R.string.tutorial_get_started_description)
            )
            .performScrollTo()
            .performClick()
    }

    // Fake repository for isolated UI testing.
    private class FakeTutorialRepository(
        tutorialCompleted: Boolean = false
    ) : CapabilityPreferencesRepository {

        override val preferences =
            MutableStateFlow(
                CapabilityPreferences(
                    canWalk = true,
                    canDoMentalArithmetic = true
                )
            )

        override val isOnboardingCompleted =
            MutableStateFlow(false)

        override val isTutorialCompleted =
            MutableStateFlow(tutorialCompleted)

        var completeTutorialCalls = 0
            private set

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
            completeTutorialCalls++
            isTutorialCompleted.value = true
        }
    }
}
