package com.example.stopscrolling.ui.statistics

import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.stopscrolling.R
import com.example.stopscrolling.data.DailyUsage
import com.example.stopscrolling.ui.theme.StopScrollingTheme
import com.example.stopscrolling.usage.WeekdaySlot
import com.example.stopscrolling.usage.WeeklyChartDataBuilder
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.util.Calendar
import java.util.TimeZone

@RunWith(AndroidJUnit4::class)
class WeeklyBarChartTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val utc = TimeZone.getTimeZone("UTC")

    private fun dayStart(month: Int, day: Int): Long {
        return Calendar.getInstance(utc).apply {
            set(2026, month, day, 0, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    @Test
    fun noDataState_displaysEmptyMessageAndAccessibleSummary() {
        val emptyData = WeeklyChartDataBuilder.build(
            archivedDays = emptyList(),
            todayLiveMillis = null,
            nowMillis = dayStart(Calendar.NOVEMBER, 30) + 9 * 60 * 60_000L,
            timeZone = utc
        )

        val title = context.getString(R.string.weekly_chart_no_data_title)
        val subtitle = context.getString(R.string.weekly_chart_no_data_subtitle)

        composeRule.setContent {
            StopScrollingTheme {
                WeeklyBarChart(data = emptyData)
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
            .onNodeWithTag(WEEKLY_CHART_SUMMARY_TAG)
            .assertIsDisplayed()
            .assertContentDescriptionEquals("$title. $subtitle")
    }

    @Test
    fun populatedWeek_displaysSevenBarsTodayLiveAndNoDataLabels() {
        val monStart = dayStart(Calendar.NOVEMBER, 30)
        val wedNoon = dayStart(Calendar.DECEMBER, 2) + 12 * 60 * 60_000L

        val data = WeeklyChartDataBuilder.build(
            archivedDays = listOf(
                DailyUsage(monStart, 60 * 60_000L) // Mon: 1 h
            ),
            todayLiveMillis = 120 * 60_000L, // Wed (today): 2 h
            nowMillis = wedNoon,
            timeZone = utc
        )

        composeRule.setContent {
            StopScrollingTheme {
                WeeklyBarChart(data = data)
            }
        }

        for (slot in WeekdaySlot.entries) {
            composeRule
                .onNodeWithTag(weeklyBarTestTag(slot))
                .assertIsDisplayed()
        }

        val expectedMonDesc = context.getString(
            R.string.weekly_chart_bar_description_value,
            context.getString(R.string.weekday_full_mon),
            context.getString(R.string.duration_hours, 1)
        )

        val expectedTueDesc = context.getString(
            R.string.weekly_chart_bar_description_no_data,
            context.getString(R.string.weekday_full_tue)
        )

        val expectedWedDesc = context.getString(
            R.string.weekly_chart_bar_description_today,
            context.getString(R.string.weekday_full_wed),
            context.getString(R.string.duration_hours, 2)
        )

        composeRule
            .onNodeWithTag(weeklyBarTestTag(WeekdaySlot.MONDAY))
            .assertContentDescriptionEquals(expectedMonDesc)

        composeRule
            .onNodeWithTag(weeklyBarTestTag(WeekdaySlot.TUESDAY))
            .assertContentDescriptionEquals(expectedTueDesc)

        composeRule
            .onNodeWithTag(weeklyBarTestTag(WeekdaySlot.WEDNESDAY))
            .assertContentDescriptionEquals(expectedWedDesc)

        // Verify the complete accessibility summary, including
        // total usage duration and the number of recorded days.
        composeRule
            .onNodeWithTag(WEEKLY_CHART_SUMMARY_TAG)
            .assertIsDisplayed()
            .assertContentDescriptionEquals(
                "Weekly screen time total: 3 h across 2 days recorded."
            )
    }

    @Test
    fun zeroUsageDay_isAnnouncedAsZeroMinutesInsteadOfNoData() {
        val monStart = dayStart(Calendar.NOVEMBER, 30)
        val wedNoon = dayStart(Calendar.DECEMBER, 2) + 12 * 60 * 60_000L

        val data = WeeklyChartDataBuilder.build(
            archivedDays = listOf(DailyUsage(monStart, 0L)),
            todayLiveMillis = 30 * 60_000L,
            nowMillis = wedNoon,
            timeZone = utc
        )

        composeRule.setContent {
            StopScrollingTheme {
                WeeklyBarChart(data = data)
            }
        }

        val expectedMonDesc = context.getString(
            R.string.weekly_chart_bar_description_value,
            context.getString(R.string.weekday_full_mon),
            context.getString(R.string.duration_minutes, 0)
        )

        val expectedTueDesc = context.getString(
            R.string.weekly_chart_bar_description_no_data,
            context.getString(R.string.weekday_full_tue)
        )

        composeRule
            .onNodeWithTag(weeklyBarTestTag(WeekdaySlot.MONDAY))
            .assertContentDescriptionEquals(expectedMonDesc)

        composeRule
            .onNodeWithTag(weeklyBarTestTag(WeekdaySlot.TUESDAY))
            .assertContentDescriptionEquals(expectedTueDesc)
    }
}