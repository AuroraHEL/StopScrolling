package com.example.stopscrolling.ui.dashboard

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.stopscrolling.R
import com.example.stopscrolling.ui.theme.StopScrollingTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** US-31: the streak card, including the accessibility labels and the empty state. */
@RunWith(AndroidJUnit4::class)
class StreakCardTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    private fun days(count: Int): String =
        context.resources.getQuantityString(R.plurals.streak_days, count, count)

    @Test
    fun showsTheStreakInDays_andTheIconHasAContentDescription() {
        composeRule.setContent {
            StopScrollingTheme {
                StreakCard(
                    state = StreakUiState(streakDays = 3, isLoading = false),
                    hasGroups = true
                )
            }
        }

        composeRule.onNodeWithText(context.getString(R.string.streak_title)).assertIsDisplayed()
        composeRule.onNodeWithText(days(3)).assertIsDisplayed()
        composeRule
            .onNodeWithContentDescription(
                context.getString(R.string.streak_icon_description),
                useUnmergedTree = true
            )
            .assertIsDisplayed()
    }

    @Test
    fun usesTheSingularForOneDay() {
        composeRule.setContent {
            StopScrollingTheme {
                StreakCard(
                    state = StreakUiState(streakDays = 1, isLoading = false),
                    hasGroups = true
                )
            }
        }

        composeRule.onNodeWithText(days(1)).assertIsDisplayed()
    }

    @Test
    fun showsTheInProgressNotice_whenTheStreakIsRunning() {
        composeRule.setContent {
            StopScrollingTheme {
                StreakCard(
                    state = StreakUiState(streakDays = 2, isLoading = false),
                    hasGroups = true
                )
            }
        }

        composeRule
            .onNodeWithText(
                context.getString(R.string.streak_subtitle, 10),
                substring = true
            )
            .assertIsDisplayed()
    }

    @Test
    fun withoutAnyGroup_explainsHowToStartAStreak() {
        composeRule.setContent {
            StopScrollingTheme {
                StreakCard(
                    state = StreakUiState(streakDays = 0, isLoading = false),
                    hasGroups = false
                )
            }
        }

        composeRule
            .onNodeWithText(
                context.getString(R.string.streak_no_group_message, 10),
                substring = true
            )
            .assertIsDisplayed()
    }

    @Test
    fun whileLoading_showsTheLoadingText() {
        composeRule.setContent {
            StopScrollingTheme {
                StreakCard(
                    state = StreakUiState(isLoading = true),
                    hasGroups = true
                )
            }
        }

        composeRule.onNodeWithText(context.getString(R.string.streak_loading)).assertIsDisplayed()
    }
}
