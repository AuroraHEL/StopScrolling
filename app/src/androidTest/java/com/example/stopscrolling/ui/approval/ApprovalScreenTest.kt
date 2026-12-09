package com.example.stopscrolling.ui.approval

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
import com.example.stopscrolling.ui.theme.StopScrollingTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** US-24: the approval screen, its buttons and its accessibility. */
@RunWith(AndroidJUnit4::class)
class ApprovalScreenTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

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

    @Test
    fun pending_showsTheRequesterTheGroupAndTheTimeLeft() {
        show(pending)

        composeRule.onNodeWithText(context.getString(R.string.approval_title)).assertIsDisplayed()
        composeRule
            .onNodeWithText(
                context.getString(R.string.approval_message, "Aurora's phone", 15, "Social Media")
            )
            .assertIsDisplayed()
        composeRule
            .onNodeWithText(context.getString(R.string.approval_remaining, 24))
            .assertIsDisplayed()
    }

    @Test
    fun pending_withoutARequesterName_saysAFriend() {
        show(pending.copy(requesterName = null))

        composeRule
            .onNodeWithText(
                context.getString(R.string.approval_message_unknown_requester, 15, "Social Media")
            )
            .assertIsDisplayed()
    }

    @Test
    fun approveAndDeny_callTheirActions() {
        var approved = 0
        var denied = 0
        show(pending, onApprove = { approved++ }, onDeny = { denied++ })

        composeRule.onNodeWithTag(APPROVAL_APPROVE_TAG).performClick()
        composeRule.onNodeWithTag(APPROVAL_DENY_TAG).performClick()

        assertEquals(1, approved)
        assertEquals(1, denied)
    }

    @Test
    fun theButtonsAreBigEnoughToTouch() {
        show(pending)

        composeRule.onNodeWithTag(APPROVAL_APPROVE_TAG).assertHeightIsAtLeast(48.dp).assertIsEnabled()
        composeRule.onNodeWithTag(APPROVAL_DENY_TAG).assertHeightIsAtLeast(48.dp).assertIsEnabled()
    }

    @Test
    fun theApproveButton_showsTheMinutes() {
        show(pending)

        composeRule
            .onNodeWithText(context.getString(R.string.approval_approve, 15))
            .assertIsDisplayed()
    }

    @Test
    fun whileSending_theButtonsAreDisabled_andTheProgressIsShown() {
        show(pending.copy(isSending = true))

        composeRule.onNodeWithTag(APPROVAL_APPROVE_TAG).assertIsNotEnabled()
        composeRule.onNodeWithTag(APPROVAL_DENY_TAG).assertIsNotEnabled()
        composeRule.onNodeWithText(context.getString(R.string.approval_sending)).assertIsDisplayed()
    }

    @Test
    fun done_showsTheResult_andCloseWorks() {
        var closed = 0
        show(ApprovalUiState.Done(approved = true), onClose = { closed++ })

        composeRule
            .onNodeWithText(context.getString(R.string.approval_done_approved))
            .assertIsDisplayed()
        composeRule.onNodeWithTag(APPROVAL_CLOSE_TAG).assertHeightIsAtLeast(48.dp).performClick()

        assertEquals(1, closed)
    }

    @Test
    fun denied_showsTheDeniedMessage() {
        show(ApprovalUiState.Done(approved = false))

        composeRule
            .onNodeWithText(context.getString(R.string.approval_done_denied))
            .assertIsDisplayed()
    }

    @Test
    fun expired_showsItsMessage() {
        show(ApprovalUiState.Expired)

        composeRule.onNodeWithText(context.getString(R.string.approval_expired)).assertIsDisplayed()
    }

    @Test
    fun notFound_showsItsMessage() {
        show(ApprovalUiState.NotFound)

        composeRule.onNodeWithText(context.getString(R.string.approval_not_found)).assertIsDisplayed()
    }

    @Test
    fun sendFailed_showsItsMessage() {
        show(ApprovalUiState.SendFailed)

        composeRule.onNodeWithText(context.getString(R.string.approval_send_failed)).assertIsDisplayed()
    }
}
