package com.example.stopscrolling.ui.overlay

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.stopscrolling.R
import com.example.stopscrolling.data.LimitType
import com.example.stopscrolling.friendrequest.FriendUnlockRequestManager
import com.example.stopscrolling.friendrequest.FriendUnlockTransport
import com.example.stopscrolling.friendrequest.FriendUnlockTransportResult
import com.example.stopscrolling.friendrequest.UnlockRequestPayload
import com.example.stopscrolling.friendrequest.UnlockResponse
import com.example.stopscrolling.ui.friendrequest.FRIEND_UNLOCK_CANCEL_BUTTON_TAG
import com.example.stopscrolling.ui.friendrequest.FRIEND_UNLOCK_DENIED_TAG
import com.example.stopscrolling.ui.friendrequest.FriendUnlockContainer
import com.example.stopscrolling.ui.friendrequest.FriendUnlockViewModel
import com.example.stopscrolling.ui.theme.StopScrollingTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class OverlayFriendUnlockIntegrationTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    private fun softRequest() = OverlayRequest(
        groupId = 7,
        groupName = "Social Media",
        limitType = LimitType.SOFT,
        usedMinutes = 35,
        limitMinutes = 30
    )

    @Test
    fun softLimitOverlay_withoutFriendContent_hidesAskFriendButton() {
        composeRule.setContent {
            StopScrollingTheme {
                OverlayContent(
                    request = softRequest(),
                    onGoHome = {},
                    onExtensionGranted = {},
                    friendUnlockContent = null
                )
            }
        }

        composeRule
            .onNodeWithTag(SOFT_LIMIT_ASK_FRIEND_BUTTON_TAG)
            .assertDoesNotExist()
    }

    @Test
    fun softLimitOverlay_friendApproved_grantsExtensionOnce() {
        var grantedCount = 0
        val manager = FriendUnlockRequestManager(
            transport = object : FriendUnlockTransport {
                override suspend fun sendUnlockRequest(
                    partnerAddress: String,
                    payload: UnlockRequestPayload
                ): FriendUnlockTransportResult {
                    return FriendUnlockTransportResult.Response(
                        UnlockResponse.Approved(payload.requestId)
                    )
                }
            },
            requestIdGenerator = { "req-approve" }
        )
        val viewModel = FriendUnlockViewModel(
            requestManager = manager,
            partnerName = "Adeline's Phone",
            partnerAddress = "AA:BB:CC:DD:EE:FF",
            groupName = "Social Media"
        )

        composeRule.setContent {
            StopScrollingTheme {
                OverlayContent(
                    request = softRequest(),
                    onGoHome = {},
                    onExtensionGranted = { grantedCount++ },
                    friendUnlockContent = { onApproved, onCancel ->
                        FriendUnlockContainer(
                            viewModel = viewModel,
                            onCancel = onCancel,
                            onApproved = onApproved
                        )
                    }
                )
            }
        }

        composeRule.onNodeWithTag(SOFT_LIMIT_ASK_FRIEND_BUTTON_TAG).assertIsDisplayed().performClick()
        composeRule.waitForIdle()

        assertEquals(1, grantedCount)
    }

    @Test
    fun softLimitOverlay_friendDenied_keepsBlockedAndReturnsToChoices() {
        var grantedCount = 0
        val manager = FriendUnlockRequestManager(
            transport = object : FriendUnlockTransport {
                override suspend fun sendUnlockRequest(
                    partnerAddress: String,
                    payload: UnlockRequestPayload
                ): FriendUnlockTransportResult {
                    return FriendUnlockTransportResult.Response(
                        UnlockResponse.Denied(payload.requestId)
                    )
                }
            },
            requestIdGenerator = { "req-deny" }
        )
        val viewModel = FriendUnlockViewModel(
            requestManager = manager,
            partnerName = "Adeline's Phone",
            partnerAddress = "AA:BB:CC:DD:EE:FF",
            groupName = "Social Media"
        )

        composeRule.setContent {
            StopScrollingTheme {
                OverlayContent(
                    request = softRequest(),
                    onGoHome = {},
                    onExtensionGranted = { grantedCount++ },
                    friendUnlockContent = { onApproved, onCancel ->
                        FriendUnlockContainer(
                            viewModel = viewModel,
                            onCancel = onCancel,
                            onApproved = onApproved
                        )
                    }
                )
            }
        }

        composeRule.onNodeWithTag(SOFT_LIMIT_ASK_FRIEND_BUTTON_TAG).performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag(FRIEND_UNLOCK_DENIED_TAG).assertIsDisplayed()
        assertEquals(0, grantedCount)

        // Tapping Back to challenge choices returns to SoftLimitScreen so Math/Walking remain usable.
        composeRule.onNodeWithTag(FRIEND_UNLOCK_CANCEL_BUTTON_TAG).performClick()
        composeRule.waitForIdle()

        composeRule
            .onNodeWithText(context.getString(R.string.overlay_soft_title))
            .assertIsDisplayed()
        composeRule
            .onNodeWithTag(SOFT_LIMIT_ASK_FRIEND_BUTTON_TAG)
            .assertIsDisplayed()
        assertEquals(0, grantedCount)
    }
}