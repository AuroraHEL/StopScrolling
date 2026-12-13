package com.example.stopscrolling.ui.approval

import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.junit4.accessibility.enableAccessibilityChecks
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.SdkSuppress
import androidx.test.platform.app.InstrumentationRegistry
import com.example.stopscrolling.R
import com.example.stopscrolling.ui.theme.StopScrollingTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * US-24: the approval screen, its buttons and its accessibility.
 * PC-04: additional UI semantics and automated accessibility checks.
 */
@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
class ApprovalScreenTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val context =
        InstrumentationRegistry.getInstrumentation().targetContext

    private val pending = ApprovalUiState.Pending(
        requesterName = "Aurora's phone",
        groupName = "Social Media",
        extensionMinutes = 15,
        remainingSeconds = 24
    )

    private fun show(
        state: ApprovalUiState,
        onApprove: () -> Unit = {},
        onDeny: () -> Unit = {},
        onClose: () -> Unit = {}
    ) {
        composeRule.setContent {
            StopScrollingTheme {
                ApprovalScreen(
                    state = state,
                    onApprove = onApprove,
                    onDeny = onDeny,
                    onClose = onClose
                )
            }
        }
    }

    // Existing US-24 tests

    @Test
    fun pending_showsTheRequesterTheGroupAndTheTimeLeft() {
        show(pending)

        composeRule
            .onNodeWithText(context.getString(R.string.approval_title))
            .assertIsDisplayed()

        composeRule
            .onNodeWithText(
                context.getString(
                    R.string.approval_message,
                    "Aurora's phone",
                    15,
                    "Social Media"
                )
            )
            .assertIsDisplayed()

        composeRule
            .onNodeWithText(
                context.getString(R.string.approval_remaining, 24)
            )
            .assertIsDisplayed()
    }

    @Test
    fun pending_withoutARequesterName_saysAFriend() {
        show(pending.copy(requesterName = null))

        composeRule
            .onNodeWithText(
                context.getString(
                    R.string.approval_message_unknown_requester,
                    15,
                    "Social Media"
                )
            )
            .assertIsDisplayed()
    }

    @Test
    fun approveAndDeny_callTheirActions() {
        var approved = 0
        var denied = 0

        show(
            pending,
            onApprove = { approved++ },
            onDeny = { denied++ }
        )

        composeRule
            .onNodeWithTag(APPROVAL_APPROVE_TAG)
            .performClick()

        composeRule
            .onNodeWithTag(APPROVAL_DENY_TAG)
            .performClick()

        assertEquals(1, approved)
        assertEquals(1, denied)
    }

    @Test
    fun theButtonsAreBigEnoughToTouch() {
        show(pending)

        composeRule
            .onNodeWithTag(APPROVAL_APPROVE_TAG)
            .assertHeightIsAtLeast(48.dp)
            .assertIsEnabled()

        composeRule
            .onNodeWithTag(APPROVAL_DENY_TAG)
            .assertHeightIsAtLeast(48.dp)
            .assertIsEnabled()
    }

    @Test
    fun theApproveButton_showsTheMinutes() {
        show(pending)

        composeRule
            .onNodeWithText(
                context.getString(R.string.approval_approve, 15)
            )
            .assertIsDisplayed()
    }

    @Test
    fun whileSending_theButtonsAreDisabled_andTheProgressIsShown() {
        show(pending.copy(isSending = true))

        composeRule
            .onNodeWithTag(APPROVAL_APPROVE_TAG)
            .assertIsNotEnabled()

        composeRule
            .onNodeWithTag(APPROVAL_DENY_TAG)
            .assertIsNotEnabled()

        composeRule
            .onNodeWithText(context.getString(R.string.approval_sending))
            .assertIsDisplayed()
    }

    @Test
    fun done_showsTheResult_andCloseWorks() {
        var closed = 0

        show(
            ApprovalUiState.Done(approved = true),
            onClose = { closed++ }
        )

        composeRule
            .onNodeWithText(
                context.getString(R.string.approval_done_approved)
            )
            .assertIsDisplayed()

        composeRule
            .onNodeWithTag(APPROVAL_CLOSE_TAG)
            .assertHeightIsAtLeast(48.dp)
            .performClick()

        assertEquals(1, closed)
    }

    @Test
    fun denied_showsTheDeniedMessage() {
        show(ApprovalUiState.Done(approved = false))

        composeRule
            .onNodeWithText(
                context.getString(R.string.approval_done_denied)
            )
            .assertIsDisplayed()
    }

    @Test
    fun expired_showsItsMessage() {
        show(ApprovalUiState.Expired)

        composeRule
            .onNodeWithText(context.getString(R.string.approval_expired))
            .assertIsDisplayed()
    }

    @Test
    fun notFound_showsItsMessage() {
        show(ApprovalUiState.NotFound)

        composeRule
            .onNodeWithText(context.getString(R.string.approval_not_found))
            .assertIsDisplayed()
    }

    @Test
    fun sendFailed_showsItsMessage() {
        show(ApprovalUiState.SendFailed)

        composeRule
            .onNodeWithText(
                context.getString(R.string.approval_send_failed)
            )
            .assertIsDisplayed()
    }

    // PC-04: Accessibility semantics tests

    @Test
    fun screenTitle_hasHeadingSemantics() {
        show(pending)

        composeRule
            .onNodeWithText(
                context.getString(R.string.approval_title)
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
        val state = androidx.compose.runtime.mutableStateOf<ApprovalUiState>(
            pending
        )

        composeRule.setContent {
            StopScrollingTheme {
                ApprovalScreen(
                    state = state.value,
                    onApprove = {},
                    onDeny = {},
                    onClose = {}
                )
            }
        }

        composeRule
            .onNodeWithTag(APPROVAL_APPROVE_TAG)
            .assertIsDisplayed()
            .assertHasClickAction()
            .assertTextEquals(
                context.getString(R.string.approval_approve, 15)
            )

        composeRule
            .onNodeWithTag(APPROVAL_DENY_TAG)
            .assertIsDisplayed()
            .assertHasClickAction()
            .assertTextEquals(
                context.getString(R.string.approval_deny)
            )

        composeRule.runOnIdle {
            state.value = ApprovalUiState.Done(approved = true)
        }

        composeRule
            .onNodeWithTag(APPROVAL_CLOSE_TAG)
            .assertIsDisplayed()
            .assertHasClickAction()
            .assertTextEquals(
                context.getString(R.string.approval_close)
            )
    }

    @Test
    fun finalStatus_hasPoliteLiveRegion() {
        val state = androidx.compose.runtime.mutableStateOf<ApprovalUiState>(
            ApprovalUiState.Done(approved = true)
        )

        composeRule.setContent {
            StopScrollingTheme {
                ApprovalScreen(
                    state = state.value,
                    onApprove = {},
                    onDeny = {},
                    onClose = {}
                )
            }
        }

        val finalStates = listOf(
            ApprovalUiState.Done(approved = true) to
                    R.string.approval_done_approved,

            ApprovalUiState.Done(approved = false) to
                    R.string.approval_done_denied,

            ApprovalUiState.Expired to
                    R.string.approval_expired,

            ApprovalUiState.NotFound to
                    R.string.approval_not_found,

            ApprovalUiState.SendFailed to
                    R.string.approval_send_failed
        )

        for ((finalState, messageRes) in finalStates) {
            composeRule.runOnIdle {
                state.value = finalState
            }

            composeRule
                .onNodeWithTag(APPROVAL_STATUS_TAG)
                .assertIsDisplayed()
                .assertTextEquals(context.getString(messageRes))
                .assert(
                    SemanticsMatcher.expectValue(
                        SemanticsProperties.LiveRegion,
                        LiveRegionMode.Polite
                    )
                )
        }
    }

    // PC-04: Automated accessibility checks

    @Test
    @SdkSuppress(minSdkVersion = 34)
    fun pendingState_passesAccessibilityChecks() {
        composeRule.enableAccessibilityChecks()

        show(pending)

        composeRule
            .onNodeWithTag(APPROVAL_APPROVE_TAG)
            .assertIsDisplayed()
            .assertIsEnabled()

        composeRule
            .onNodeWithTag(APPROVAL_DENY_TAG)
            .assertIsDisplayed()
            .assertIsEnabled()

        composeRule
            .onRoot()
            .tryPerformAccessibilityChecks()
    }

    @Test
    @SdkSuppress(minSdkVersion = 34)
    fun sendingState_passesAccessibilityChecks() {
        composeRule.enableAccessibilityChecks()

        show(pending.copy(isSending = true))

        composeRule
            .onNodeWithTag(APPROVAL_APPROVE_TAG)
            .assertIsNotEnabled()

        composeRule
            .onNodeWithTag(APPROVAL_DENY_TAG)
            .assertIsNotEnabled()

        composeRule
            .onNodeWithText(
                context.getString(R.string.approval_sending)
            )
            .assertIsDisplayed()

        composeRule
            .onRoot()
            .tryPerformAccessibilityChecks()
    }

    @Test
    @SdkSuppress(minSdkVersion = 34)
    fun approvedState_passesAccessibilityChecks() {
        composeRule.enableAccessibilityChecks()

        show(ApprovalUiState.Done(approved = true))

        composeRule
            .onNodeWithTag(APPROVAL_STATUS_TAG)
            .assertIsDisplayed()
            .assertTextEquals(
                context.getString(R.string.approval_done_approved)
            )

        composeRule
            .onNodeWithTag(APPROVAL_CLOSE_TAG)
            .assertIsDisplayed()

        composeRule
            .onRoot()
            .tryPerformAccessibilityChecks()
    }

    @Test
    @SdkSuppress(minSdkVersion = 34)
    fun deniedState_passesAccessibilityChecks() {
        composeRule.enableAccessibilityChecks()

        show(ApprovalUiState.Done(approved = false))

        composeRule
            .onNodeWithTag(APPROVAL_STATUS_TAG)
            .assertIsDisplayed()
            .assertTextEquals(
                context.getString(R.string.approval_done_denied)
            )

        composeRule
            .onNodeWithTag(APPROVAL_CLOSE_TAG)
            .assertIsDisplayed()

        composeRule
            .onRoot()
            .tryPerformAccessibilityChecks()
    }

    @Test
    @SdkSuppress(minSdkVersion = 34)
    fun expiredState_passesAccessibilityChecks() {
        composeRule.enableAccessibilityChecks()

        show(ApprovalUiState.Expired)

        composeRule
            .onNodeWithTag(APPROVAL_STATUS_TAG)
            .assertIsDisplayed()
            .assertTextEquals(
                context.getString(R.string.approval_expired)
            )

        composeRule
            .onNodeWithTag(APPROVAL_CLOSE_TAG)
            .assertIsDisplayed()

        composeRule
            .onRoot()
            .tryPerformAccessibilityChecks()
    }

    @Test
    @SdkSuppress(minSdkVersion = 34)
    fun notFoundState_passesAccessibilityChecks() {
        composeRule.enableAccessibilityChecks()

        show(ApprovalUiState.NotFound)

        composeRule
            .onNodeWithTag(APPROVAL_STATUS_TAG)
            .assertIsDisplayed()
            .assertTextEquals(
                context.getString(R.string.approval_not_found)
            )

        composeRule
            .onNodeWithTag(APPROVAL_CLOSE_TAG)
            .assertIsDisplayed()

        composeRule
            .onRoot()
            .tryPerformAccessibilityChecks()
    }

    @Test
    @SdkSuppress(minSdkVersion = 34)
    fun sendFailedState_passesAccessibilityChecks() {
        composeRule.enableAccessibilityChecks()

        show(ApprovalUiState.SendFailed)

        composeRule
            .onNodeWithTag(APPROVAL_STATUS_TAG)
            .assertIsDisplayed()
            .assertTextEquals(
                context.getString(R.string.approval_send_failed)
            )

        composeRule
            .onNodeWithTag(APPROVAL_CLOSE_TAG)
            .assertIsDisplayed()

        composeRule
            .onRoot()
            .tryPerformAccessibilityChecks()
    }
}