package com.example.stopscrolling.ui.settings

import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.stopscrolling.R
import com.example.stopscrolling.demo.DemoSeedResult
import com.example.stopscrolling.ui.theme.StopScrollingTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** PC-06: the demo data section of the Settings. */
@RunWith(AndroidJUnit4::class)
class DemoDataContentTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    private fun show(state: DemoDataUiState, onLoad: () -> Unit = {}) {
        composeRule.setContent {
            StopScrollingTheme {
                DemoDataContent(state = state, onLoad = onLoad)
            }
        }
    }

    @Test
    fun idle_showsTheExplanationAndAButtonThatIsBigEnough() {
        show(DemoDataUiState())

        composeRule.onNodeWithText(context.getString(R.string.demo_data_title)).assertIsDisplayed()
        composeRule.onNodeWithText(context.getString(R.string.demo_data_description)).assertIsDisplayed()
        composeRule
            .onNodeWithTag(DEMO_DATA_LOAD_TAG)
            .assertIsEnabled()
            .assertHeightIsAtLeast(48.dp)
    }

    @Test
    fun theButtonCallsTheAction() {
        var taps = 0
        show(DemoDataUiState(), onLoad = { taps++ })

        composeRule.onNodeWithTag(DEMO_DATA_LOAD_TAG).performClick()

        assertEquals(1, taps)
    }

    @Test
    fun whileLoading_theButtonIsDisabled_andTheProgressIsShown() {
        show(DemoDataUiState(isSeeding = true))

        composeRule.onNodeWithTag(DEMO_DATA_LOAD_TAG).assertIsNotEnabled()
        composeRule.onNodeWithText(context.getString(R.string.demo_data_loading)).assertIsDisplayed()
    }

    @Test
    fun afterTheLoading_theResultIsShown() {
        show(
            DemoDataUiState(
                result = DemoSeedResult(
                    daysSaved = 34,
                    groupsCreated = 2,
                    groupsAlreadyThere = 0,
                    hasAnyGroup = true
                )
            )
        )

        composeRule
            .onNodeWithText(context.getString(R.string.demo_data_done, 34, 2))
            .assertIsDisplayed()
    }

    @Test
    fun withoutAnyGroup_theResultExplainsWhatToDo() {
        show(
            DemoDataUiState(
                result = DemoSeedResult(
                    daysSaved = 34,
                    groupsCreated = 0,
                    groupsAlreadyThere = 0,
                    hasAnyGroup = false
                )
            )
        )

        composeRule
            .onNodeWithText(context.getString(R.string.demo_data_no_group_hint))
            .assertIsDisplayed()
    }

    @Test
    fun afterAnError_theErrorIsShown_andTheButtonWorksAgain() {
        show(DemoDataUiState(hasError = true))

        composeRule.onNodeWithText(context.getString(R.string.demo_data_error)).assertIsDisplayed()
        composeRule.onNodeWithTag(DEMO_DATA_LOAD_TAG).assertIsEnabled()
    }
}
