package com.example.stopscrolling.ui.friendrequest

import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertContentDescriptionContains
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.tryPerformAccessibilityChecks
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.junit4.accessibility.enableAccessibilityChecks
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.SdkSuppress
import androidx.test.platform.app.InstrumentationRegistry
import com.example.stopscrolling.R
import com.example.stopscrolling.friendrequest.FriendUnlockError
import com.example.stopscrolling.friendrequest.FriendUnlockRequestManager
import com.example.stopscrolling.friendrequest.FriendUnlockTransport
import com.example.stopscrolling.friendrequest.FriendUnlockTransportResult
import com.example.stopscrolling.friendrequest.UnlockRequestPayload
import com.example.stopscrolling.friendrequest.UnlockResponse
import com.example.stopscrolling.ui.theme.StopScrollingTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
@OptIn(ExperimentalTestApi::class)
class FriendUnlockScreenTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val context =
        InstrumentationRegistry.getInstrumentation().targetContext

    private val partnerName = "Adeline's Pixel"
    private val groupName = "Social Media"

    // --------------------------------------------------
    // Existing US-23 / US-25 UI tests
    // --------------------------------------------------

    @Test
    fun waitingState_displaysProgressDescriptionAndCancelButton() {
        var cancelled = false

        composeRule.setContent {
            StopScrollingTheme {
                FriendUnlockScreen(
                    state = FriendUnlockUiState(
                        partnerName = partnerName,
                        groupName = groupName,
                        status = FriendUnlockUiStatus.Waiting
                    ),
                    onRetry = {},
                    onCancel = { cancelled = true }
                )
            }
        }

        composeRule
            .onNodeWithTag(FRIEND_UNLOCK_WAITING_TAG)
            .assertIsDisplayed()

        composeRule
            .onNodeWithTag(FRIEND_UNLOCK_PROGRESS_TAG)
            .assertIsDisplayed()
            .assertContentDescriptionContains(
                context.getString(
                    R.string.friend_unlock_waiting_progress_description,
                    partnerName
                )
            )

        composeRule
            .onNodeWithText(
                context.getString(
                    R.string.friend_unlock_waiting_title,
                    partnerName
                )
            )
            .assertIsDisplayed()

        composeRule
            .onNodeWithTag(FRIEND_UNLOCK_CANCEL_BUTTON_TAG)
            .performClick()

        assertTrue(cancelled)
    }

    @Test
    fun deniedState_displaysDeclinedMessageAndBackButtonCallsOnCancel() {
        var returnedToChoices = false

        composeRule.setContent {
            StopScrollingTheme {
                FriendUnlockScreen(
                    state = FriendUnlockUiState(
                        partnerName = partnerName,
                        groupName = groupName,
                        status = FriendUnlockUiStatus.Denied
                    ),
                    onRetry = {},
                    onCancel = { returnedToChoices = true }
                )
            }
        }

        composeRule
            .onNodeWithTag(FRIEND_UNLOCK_DENIED_TAG)
            .assertIsDisplayed()

        composeRule
            .onNodeWithText(
                context.getString(R.string.friend_unlock_denied_title)
            )
            .assertIsDisplayed()

        composeRule
            .onNodeWithTag(FRIEND_UNLOCK_CANCEL_BUTTON_TAG)
            .performClick()

        assertTrue(returnedToChoices)
    }

    @Test
    fun errorState_displaysTimeoutMessageAndInvokesRetryAndCancel() {
        var retried = false
        var cancelled = false

        composeRule.setContent {
            StopScrollingTheme {
                FriendUnlockScreen(
                    state = FriendUnlockUiState(
                        partnerName = partnerName,
                        groupName = groupName,
                        status = FriendUnlockUiStatus.Error(
                            FriendUnlockError.TIMEOUT
                        )
                    ),
                    onRetry = { retried = true },
                    onCancel = { cancelled = true }
                )
            }
        }

        composeRule
            .onNodeWithTag(FRIEND_UNLOCK_ERROR_TAG)
            .assertIsDisplayed()

        composeRule
            .onNodeWithText(
                context.getString(R.string.friend_unlock_error_timeout)
            )
            .assertIsDisplayed()

        composeRule
            .onNodeWithTag(FRIEND_UNLOCK_RETRY_BUTTON_TAG)
            .performClick()

        composeRule
            .onNodeWithTag(FRIEND_UNLOCK_CANCEL_BUTTON_TAG)
            .performClick()

        assertTrue(retried)
        assertTrue(cancelled)
    }

    @Test
    fun approvedState_displaysConfirmationAndHidesCancelButton() {
        composeRule.setContent {
            StopScrollingTheme {
                FriendUnlockScreen(
                    state = FriendUnlockUiState(
                        partnerName = partnerName,
                        groupName = groupName,
                        status = FriendUnlockUiStatus.Approved("req-1")
                    ),
                    onRetry = {},
                    onCancel = {}
                )
            }
        }

        composeRule
            .onNodeWithTag(FRIEND_UNLOCK_APPROVED_TAG)
            .assertIsDisplayed()

        composeRule
            .onNodeWithText(
                context.getString(R.string.friend_unlock_approved_title)
            )
            .assertIsDisplayed()

        composeRule
            .onNodeWithTag(FRIEND_UNLOCK_CANCEL_BUTTON_TAG)
            .assertDoesNotExist()
    }

    @Test
    fun container_retriesAfterTimeoutAndCallsOnApprovedOnce() {
        var attempt = 0
        var idCounter = 0

        val manager = FriendUnlockRequestManager(
            transport = object : FriendUnlockTransport {

                override suspend fun sendUnlockRequest(
                    partnerAddress: String,
                    payload: UnlockRequestPayload
                ): FriendUnlockTransportResult {
                    attempt++

                    return if (attempt == 1) {
                        FriendUnlockTransportResult.Failure(
                            FriendUnlockError.TIMEOUT
                        )
                    } else {
                        FriendUnlockTransportResult.Response(
                            UnlockResponse.Approved(payload.requestId)
                        )
                    }
                }
            },
            requestIdGenerator = { "req-${++idCounter}" }
        )

        val viewModel = FriendUnlockViewModel(
            requestManager = manager,
            partnerName = partnerName,
            partnerAddress = "AA:BB:CC:DD:EE:FF",
            groupName = groupName
        )

        var approvedCount = 0

        composeRule.setContent {
            StopScrollingTheme {
                FriendUnlockContainer(
                    viewModel = viewModel,
                    onCancel = {},
                    onApproved = { approvedCount++ }
                )
            }
        }

        composeRule.waitForIdle()

        composeRule
            .onNodeWithTag(FRIEND_UNLOCK_ERROR_TAG)
            .assertIsDisplayed()

        assertEquals(0, approvedCount)

        composeRule
            .onNodeWithTag(FRIEND_UNLOCK_RETRY_BUTTON_TAG)
            .performClick()

        composeRule.waitForIdle()

        composeRule
            .onNodeWithTag(FRIEND_UNLOCK_APPROVED_TAG)
            .assertIsDisplayed()

        assertEquals(1, approvedCount)
    }

    // --------------------------------------------------
    // PC-04: Accessibility semantics tests
    // --------------------------------------------------

    @Test
    fun screenTitle_hasHeadingSemantics() {
        launchScreen(FriendUnlockUiStatus.Waiting)

        composeRule
            .onNodeWithText(
                context.getString(R.string.friend_unlock_title)
            )
            .assertIsDisplayed()
            .assert(
                SemanticsMatcher.keyIsDefined(
                    SemanticsProperties.Heading
                )
            )
    }

    @Test
    fun actionButtons_haveAccessibleLabels() {
        val status = androidx.compose.runtime.mutableStateOf<
                FriendUnlockUiStatus
                >(FriendUnlockUiStatus.Waiting)

        composeRule.setContent {
            StopScrollingTheme {
                FriendUnlockScreen(
                    state = FriendUnlockUiState(
                        partnerName = partnerName,
                        groupName = groupName,
                        status = status.value
                    ),
                    onRetry = {},
                    onCancel = {}
                )
            }
        }

        // Waiting: Cancel
        composeRule
            .onNodeWithTag(FRIEND_UNLOCK_CANCEL_BUTTON_TAG)
            .performScrollTo()
            .assertIsDisplayed()
            .assertHasClickAction()
            .assertTextEquals(
                context.getString(R.string.friend_unlock_cancel)
            )

        // Error: Retry and Cancel
        composeRule.runOnIdle {
            status.value = FriendUnlockUiStatus.Error(
                FriendUnlockError.TIMEOUT
            )
        }

        composeRule
            .onNodeWithTag(FRIEND_UNLOCK_RETRY_BUTTON_TAG)
            .performScrollTo()
            .assertIsDisplayed()
            .assertHasClickAction()
            .assertTextEquals(
                context.getString(R.string.friend_unlock_retry)
            )

        composeRule
            .onNodeWithTag(FRIEND_UNLOCK_CANCEL_BUTTON_TAG)
            .performScrollTo()
            .assertIsDisplayed()
            .assertHasClickAction()
            .assertTextEquals(
                context.getString(R.string.friend_unlock_cancel)
            )

        // Denied: Back to choices
        composeRule.runOnIdle {
            status.value = FriendUnlockUiStatus.Denied
        }

        composeRule
            .onNodeWithTag(FRIEND_UNLOCK_CANCEL_BUTTON_TAG)
            .performScrollTo()
            .assertIsDisplayed()
            .assertHasClickAction()
            .assertTextEquals(
                context.getString(
                    R.string.friend_unlock_back_to_choices
                )
            )
    }

    @Test
    fun resultMessages_havePoliteLiveRegionSemantics() {
        val status = androidx.compose.runtime.mutableStateOf<
                FriendUnlockUiStatus
                >(FriendUnlockUiStatus.Approved("req-1"))

        composeRule.setContent {
            StopScrollingTheme {
                FriendUnlockScreen(
                    state = FriendUnlockUiState(
                        partnerName = partnerName,
                        groupName = groupName,
                        status = status.value
                    ),
                    onRetry = {},
                    onCancel = {}
                )
            }
        }

        val politeLiveRegion = SemanticsMatcher.expectValue(
            SemanticsProperties.LiveRegion,
            LiveRegionMode.Polite
        )

        // Approved
        composeRule
            .onNodeWithText(
                context.getString(R.string.friend_unlock_approved_title)
            )
            .assertIsDisplayed()
            .assert(politeLiveRegion)

        // Denied
        composeRule.runOnIdle {
            status.value = FriendUnlockUiStatus.Denied
        }

        composeRule
            .onNodeWithText(
                context.getString(R.string.friend_unlock_denied_title)
            )
            .assertIsDisplayed()
            .assert(politeLiveRegion)

        // Error
        composeRule.runOnIdle {
            status.value = FriendUnlockUiStatus.Error(
                FriendUnlockError.TIMEOUT
            )
        }

        composeRule
            .onNodeWithText(
                context.getString(
                    R.string.friend_unlock_error_title,
                    partnerName
                )
            )
            .assertIsDisplayed()
            .assert(politeLiveRegion)
    }

    // --------------------------------------------------
    // PC-04: Automated accessibility checks
    // Requires Android API 34 or higher
    // --------------------------------------------------

    @Test
    @SdkSuppress(minSdkVersion = 34)
    fun waitingState_passesAutomatedAccessibilityChecks() {
        composeRule.enableAccessibilityChecks()

        launchScreen(FriendUnlockUiStatus.Waiting)

        composeRule
            .onNodeWithTag(FRIEND_UNLOCK_WAITING_TAG)
            .assertIsDisplayed()

        composeRule
            .onRoot()
            .tryPerformAccessibilityChecks()

        composeRule
            .onNodeWithTag(FRIEND_UNLOCK_CANCEL_BUTTON_TAG)
            .performScrollTo()
            .performClick()
    }

    @Test
    @SdkSuppress(minSdkVersion = 34)
    fun approvedState_passesAutomatedAccessibilityChecks() {
        composeRule.enableAccessibilityChecks()

        launchScreen(
            FriendUnlockUiStatus.Approved("req-1")
        )

        composeRule
            .onNodeWithTag(FRIEND_UNLOCK_APPROVED_TAG)
            .assertIsDisplayed()

        composeRule
            .onRoot()
            .tryPerformAccessibilityChecks()
    }

    @Test
    @SdkSuppress(minSdkVersion = 34)
    fun deniedState_passesAutomatedAccessibilityChecks() {
        composeRule.enableAccessibilityChecks()

        launchScreen(FriendUnlockUiStatus.Denied)

        composeRule
            .onNodeWithTag(FRIEND_UNLOCK_DENIED_TAG)
            .assertIsDisplayed()

        composeRule
            .onRoot()
            .tryPerformAccessibilityChecks()

        composeRule
            .onNodeWithTag(FRIEND_UNLOCK_CANCEL_BUTTON_TAG)
            .performScrollTo()
            .performClick()
    }

    @Test
    @SdkSuppress(minSdkVersion = 34)
    fun errorState_passesAutomatedAccessibilityChecks() {
        composeRule.enableAccessibilityChecks()

        launchScreen(
            FriendUnlockUiStatus.Error(FriendUnlockError.TIMEOUT)
        )

        composeRule
            .onNodeWithTag(FRIEND_UNLOCK_ERROR_TAG)
            .assertIsDisplayed()

        composeRule
            .onRoot()
            .tryPerformAccessibilityChecks()

        composeRule
            .onNodeWithTag(FRIEND_UNLOCK_RETRY_BUTTON_TAG)
            .performScrollTo()
            .performClick()

        composeRule
            .onNodeWithTag(FRIEND_UNLOCK_CANCEL_BUTTON_TAG)
            .performScrollTo()
            .performClick()
    }

    // --------------------------------------------------
    // Test helper
    // --------------------------------------------------

    private fun launchScreen(status: FriendUnlockUiStatus) {
        composeRule.setContent {
            StopScrollingTheme {
                FriendUnlockScreen(
                    state = FriendUnlockUiState(
                        partnerName = partnerName,
                        groupName = groupName,
                        status = status
                    ),
                    onRetry = {},
                    onCancel = {}
                )
            }
        }

        composeRule.waitForIdle()
    }
}
