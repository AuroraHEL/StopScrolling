package com.example.stopscrolling.ui.statistics

import androidx.compose.ui.test.assertContentDescriptionContains
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.stopscrolling.R
import com.example.stopscrolling.data.DailyUsage
import com.example.stopscrolling.ui.theme.StopScrollingTheme
import com.example.stopscrolling.usage.MonthlyChartDataBuilder
import com.example.stopscrolling.usage.WeeklyChartDataBuilder
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.util.Calendar
import java.util.TimeZone

@RunWith(AndroidJUnit4::class)
class StatisticsScreenTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val utc = TimeZone.getTimeZone("UTC")

    private fun dayStart(day: Int): Long {
        return Calendar.getInstance(utc).apply {
            set(2026, Calendar.DECEMBER, day, 0, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    // Wed Dec 9, 2026 at 14:00 UTC, with one archived day and today's live value.
    private fun populatedState(period: StatisticsPeriod): StatisticsUiState {
        val now = dayStart(9) + 14 * 60 * 60_000L
        val archived = listOf(DailyUsage(dayStart(8), 20 * 60_000L))
        val live = 45 * 60_000L

        return StatisticsUiState(
            selectedPeriod = period,
            weekly = WeeklyChartDataBuilder.build(archived, live, now, utc),
            monthly = MonthlyChartDataBuilder.build(archived, live, now, utc),
            isLoading = false
        )
    }

    @Test
    fun loadingState_displaysLoadingIndicator() {
        composeRule.setContent {
            StopScrollingTheme {
                StatisticsScreen(
                    state = StatisticsUiState(isLoading = true),
                    onBack = {},
                    onSelectPeriod = {}
                )
            }
        }

        composeRule.onNodeWithTag(STATISTICS_LOADING_TAG).assertIsDisplayed()

        composeRule
            .onNodeWithText(context.getString(R.string.statistics_loading))
            .assertIsDisplayed()
    }

    @Test
    fun weekView_showsWeeklyChartAndSelectsWeekToggle() {
        composeRule.setContent {
            StopScrollingTheme {
                StatisticsScreen(
                    state = populatedState(StatisticsPeriod.WEEK),
                    onBack = {},
                    onSelectPeriod = {}
                )
            }
        }

        composeRule
            .onNodeWithText(context.getString(R.string.weekly_chart_title))
            .assertIsDisplayed()

        composeRule
            .onNodeWithTag(statisticsPeriodTestTag(StatisticsPeriod.WEEK))
            .assertIsSelected()
    }

    @Test
    fun monthView_showsMonthlyChartWithBarDescriptionsAndSummary() {
        composeRule.setContent {
            StopScrollingTheme {
                StatisticsScreen(
                    state = populatedState(StatisticsPeriod.MONTH),
                    onBack = {},
                    onSelectPeriod = {}
                )
            }
        }

        composeRule
            .onNodeWithText(context.getString(R.string.monthly_chart_title))
            .assertIsDisplayed()

        composeRule
            .onNodeWithTag(statisticsPeriodTestTag(StatisticsPeriod.MONTH))
            .assertIsSelected()

        composeRule
            .onNodeWithTag(MONTHLY_CHART_SUMMARY_TAG)
            .assertIsDisplayed()

        // Week 2 (Dec 7 to 13) is the current week: its bar says which days it covers.
        composeRule
            .onNodeWithTag(monthlyBarTestTag(2))
            .assertIsDisplayed()
            .assertContentDescriptionContains(
                context.getString(R.string.monthly_chart_spoken_days_range, 7, 13),
                substring = true
            )
    }

    @Test
    fun clickingMonth_callsOnSelectPeriod() {
        var selected: StatisticsPeriod? = null

        composeRule.setContent {
            StopScrollingTheme {
                StatisticsScreen(
                    state = populatedState(StatisticsPeriod.WEEK),
                    onBack = {},
                    onSelectPeriod = { selected = it }
                )
            }
        }

        composeRule
            .onNodeWithTag(statisticsPeriodTestTag(StatisticsPeriod.MONTH))
            .performClick()

        assertEquals(StatisticsPeriod.MONTH, selected)
    }

    @Test
    fun emptyMonth_displaysTheNoDataMessage() {
        val now = dayStart(2) + 9 * 60 * 60_000L

        val emptyState = StatisticsUiState(
            selectedPeriod = StatisticsPeriod.MONTH,
            weekly = WeeklyChartDataBuilder.build(emptyList(), null, now, utc),
            monthly = MonthlyChartDataBuilder.build(emptyList(), null, now, utc),
            isLoading = false
        )

        val title = context.getString(R.string.monthly_chart_no_data_title)
        val subtitle = context.getString(R.string.monthly_chart_no_data_subtitle)

        composeRule.setContent {
            StopScrollingTheme {
                StatisticsScreen(
                    state = emptyState,
                    onBack = {},
                    onSelectPeriod = {}
                )
            }
        }

        // Verify the visible text inside the cleared semantics container.
        composeRule
            .onNodeWithText(title, useUnmergedTree = true)
            .assertIsDisplayed()

        composeRule
            .onNodeWithText(subtitle, useUnmergedTree = true)
            .assertIsDisplayed()

        // Verify the combined screen-reader description.
        composeRule
            .onNodeWithTag(MONTHLY_CHART_SUMMARY_TAG)
            .assertIsDisplayed()
            .assertContentDescriptionEquals("$title. $subtitle")
    }

    @Test
    fun errorState_showsRetryButtonThatCallsOnRetry() {
        var retried = false

        composeRule.setContent {
            StopScrollingTheme {
                StatisticsScreen(
                    state = StatisticsUiState(
                        isLoading = false,
                        hasError = true
                    ),
                    onBack = {},
                    onSelectPeriod = {},
                    onRetry = { retried = true }
                )
            }
        }

        composeRule
            .onNodeWithText(context.getString(R.string.statistics_error))
            .assertIsDisplayed()

        composeRule
            .onNodeWithText(context.getString(R.string.statistics_retry))
            .performClick()

        assertEquals(true, retried)
    }

    @Test
    fun backButton_hasContentDescriptionAndCallsOnBack() {
        var backClicked = false

        composeRule.setContent {
            StopScrollingTheme {
                StatisticsScreen(
                    state = populatedState(StatisticsPeriod.WEEK),
                    onBack = { backClicked = true },
                    onSelectPeriod = {}
                )
            }
        }

        composeRule
            .onNodeWithContentDescription(context.getString(R.string.back))
            .performClick()

        assertEquals(true, backClicked)
    }
}