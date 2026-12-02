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
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.test.assertRangeInfoEquals
import androidx.compose.ui.test.onNodeWithTag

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

    @Test
    fun populatedState_scalesProgressBarsRelativeToMostUsedApp() {
        val items = listOf(
            AppUsageBreakdownItem(
                packageName = "com.google.android.youtube",
                appName = "YouTube",
                icon = null,
                durationMillis = 80 * 60_000L,
                proportion = 0.57f
            ),
            AppUsageBreakdownItem(
                packageName = "com.instagram.android",
                appName = "Instagram",
                icon = null,
                durationMillis = 40 * 60_000L,
                proportion = 0.29f
            ),
            AppUsageBreakdownItem(
                packageName = "com.spotify.music",
                appName = "Spotify",
                icon = null,
                durationMillis = 20 * 60_000L,
                proportion = 0.14f
            )
        )

        composeRule.setContent {
            StopScrollingTheme {
                UsageBreakdownScreen(
                    state = UsageBreakdownUiState(
                        items = items,
                        totalDurationMillis = 140 * 60_000L,
                        isLoading = false,
                        hasUsagePermission = true
                    ),
                    onBack = {},
                    onOpenUsageSettings = {}
                )
            }
        }

        // Top app bar is full (100%) while percentage text stays share of total (57%).
        composeRule
            .onNodeWithTag(usageBarTestTag("com.google.android.youtube"), useUnmergedTree = true)
            .assertRangeInfoEquals(ProgressBarRangeInfo(1.0f, 0f..1f))
        composeRule
            .onNodeWithText("57%", useUnmergedTree = true)
            .assertIsDisplayed()

        // Remaining apps scale relative to the most-used app (40/80 = 0.5, 20/80 = 0.25).
        composeRule
            .onNodeWithTag(usageBarTestTag("com.instagram.android"), useUnmergedTree = true)
            .assertRangeInfoEquals(ProgressBarRangeInfo(0.5f, 0f..1f))
        composeRule
            .onNodeWithText("29%", useUnmergedTree = true)
            .assertIsDisplayed()

        composeRule
            .onNodeWithTag(usageBarTestTag("com.spotify.music"), useUnmergedTree = true)
            .assertRangeInfoEquals(ProgressBarRangeInfo(0.25f, 0f..1f))
        composeRule
            .onNodeWithText("14%", useUnmergedTree = true)
            .assertIsDisplayed()
    }
}