package com.example.stopscrolling.ui.usagebreakdown

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.stopscrolling.R
import com.example.stopscrolling.ui.theme.StopScrollingTheme
import com.example.stopscrolling.usage.AppUsageBreakdownItem
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class UsageBreakdownScreenTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun loadingState_displaysLoadingMessage() {
        composeRule.setContent {
            StopScrollingTheme {
                UsageBreakdownScreen(
                    state = UsageBreakdownUiState(isLoading = true),
                    onBack = {},
                    onOpenUsageSettings = {}
                )
            }
        }

        composeRule
            .onNodeWithText(context.getString(R.string.usage_breakdown_loading))
            .assertIsDisplayed()
    }

    @Test
    fun populatedState_displaysAppsDurationsAndAccessibleRowDescriptions() {
        val items = listOf(
            AppUsageBreakdownItem(
                packageName = "com.google.android.youtube",
                appName = "YouTube",
                icon = null,
                durationMillis = 75 * 60_000L,
                proportion = 0.75f
            ),
            AppUsageBreakdownItem(
                packageName = "com.example.quickapp",
                appName = "QuickApp",
                icon = null,
                durationMillis = 30_000L,
                proportion = 0.01f
            )
        )

        composeRule.setContent {
            StopScrollingTheme {
                UsageBreakdownScreen(
                    state = UsageBreakdownUiState(
                        items = items,
                        totalDurationMillis = 75 * 60_000L + 30_000L,
                        isLoading = false,
                        hasUsagePermission = true
                    ),
                    onBack = {},
                    onOpenUsageSettings = {}
                )
            }
        }

        val expectedYouTubeDuration = context.getString(R.string.duration_hours_minutes, 1, 15)
        val expectedYouTubeDescription = context.getString(
            R.string.usage_breakdown_row_content_description,
            "YouTube",
            expectedYouTubeDuration,
            75
        )
        val expectedQuickDuration = context.getString(R.string.duration_less_than_minute)
        val expectedQuickDescription = context.getString(
            R.string.usage_breakdown_row_content_description,
            "QuickApp",
            expectedQuickDuration,
            1
        )

        composeRule
            .onNodeWithText(context.getString(R.string.usage_breakdown_total_label))
            .assertIsDisplayed()
        composeRule
            .onNodeWithContentDescription(expectedYouTubeDescription)
            .assertIsDisplayed()
        composeRule
            .onNodeWithContentDescription(expectedQuickDescription)
            .assertIsDisplayed()
        composeRule
            .onNodeWithText("YouTube", useUnmergedTree = true)
            .assertIsDisplayed()
        composeRule
            .onNodeWithText(expectedQuickDuration, useUnmergedTree = true)
            .assertIsDisplayed()
    }

    @Test
    fun emptyState_displaysEmptyMessage() {
        composeRule.setContent {
            StopScrollingTheme {
                UsageBreakdownScreen(
                    state = UsageBreakdownUiState(
                        items = emptyList(),
                        isLoading = false,
                        hasUsagePermission = true
                    ),
                    onBack = {},
                    onOpenUsageSettings = {}
                )
            }
        }

        composeRule
            .onNodeWithText(context.getString(R.string.usage_breakdown_empty_title))
            .assertIsDisplayed()
        composeRule
            .onNodeWithText(context.getString(R.string.usage_breakdown_empty_subtitle))
            .assertIsDisplayed()
    }

    @Test
    fun missingPermissionState_displaysExplanationAndOpensSettings() {
        var settingsClicks = 0

        composeRule.setContent {
            StopScrollingTheme {
                UsageBreakdownScreen(
                    state = UsageBreakdownUiState(
                        items = emptyList(),
                        isLoading = false,
                        hasUsagePermission = false
                    ),
                    onBack = {},
                    onOpenUsageSettings = { settingsClicks++ }
                )
            }
        }

        composeRule
            .onNodeWithText(context.getString(R.string.usage_breakdown_permission_missing))
            .assertIsDisplayed()
        composeRule
            .onNodeWithText(context.getString(R.string.usage_breakdown_open_settings))
            .performClick()

        assertEquals(1, settingsClicks)
    }

    @Test
    fun errorState_displaysErrorMessageAndRetries() {
        var retryClicks = 0

        composeRule.setContent {
            StopScrollingTheme {
                UsageBreakdownScreen(
                    state = UsageBreakdownUiState(
                        items = emptyList(),
                        isLoading = false,
                        hasUsagePermission = true,
                        hasError = true
                    ),
                    onBack = {},
                    onOpenUsageSettings = {},
                    onRetry = { retryClicks++ }
                )
            }
        }

        composeRule
            .onNodeWithText(context.getString(R.string.usage_breakdown_error))
            .assertIsDisplayed()
        composeRule
            .onNodeWithText(context.getString(R.string.usage_breakdown_retry))
            .performClick()

        assertEquals(1, retryClicks)
    }

    @Test
    fun backButton_callsOnBackCallback() {
        var backClicks = 0

        composeRule.setContent {
            StopScrollingTheme {
                UsageBreakdownScreen(
                    state = UsageBreakdownUiState(isLoading = false),
                    onBack = { backClicks++ },
                    onOpenUsageSettings = {}
                )
            }
        }

        composeRule
            .onNodeWithContentDescription(context.getString(R.string.back))
            .performClick()

        assertEquals(1, backClicks)
    }
}