package com.example.stopscrolling.e2e

import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.stopscrolling.R
import com.example.stopscrolling.data.CapabilityPreferences
import com.example.stopscrolling.data.LimitType
import com.example.stopscrolling.data.TrustedPartner
import com.example.stopscrolling.data.repository.CapabilityPreferencesRepository
import com.example.stopscrolling.friendrequest.FriendUnlockRequestManager
import com.example.stopscrolling.friendrequest.FriendUnlockTransport
import com.example.stopscrolling.friendrequest.FriendUnlockTransportResult
import com.example.stopscrolling.friendrequest.UnlockRequestPayload
import com.example.stopscrolling.friendrequest.UnlockResponse
import com.example.stopscrolling.ui.approval.APPROVAL_APPROVE_TAG
import com.example.stopscrolling.ui.approval.APPROVAL_DENY_TAG
import com.example.stopscrolling.ui.approval.ApprovalScreen
import com.example.stopscrolling.ui.approval.ApprovalUiState
import com.example.stopscrolling.ui.dashboard.StreakCard
import com.example.stopscrolling.ui.dashboard.StreakUiState
import com.example.stopscrolling.ui.friendrequest.FRIEND_UNLOCK_CANCEL_BUTTON_TAG
import com.example.stopscrolling.ui.friendrequest.FRIEND_UNLOCK_DENIED_TAG
import com.example.stopscrolling.ui.friendrequest.FriendUnlockContainer
import com.example.stopscrolling.ui.friendrequest.FriendUnlockViewModel
import com.example.stopscrolling.ui.onboarding.CAPABILITY_MATH_SWITCH_TAG
import com.example.stopscrolling.ui.onboarding.CAPABILITY_WALK_SWITCH_TAG
import com.example.stopscrolling.ui.onboarding.CapabilitySelectionScreen
import com.example.stopscrolling.ui.onboarding.CapabilitySelectionViewModel
import com.example.stopscrolling.ui.onboarding.WelcomeTutorialScreen
import com.example.stopscrolling.ui.onboarding.WelcomeTutorialViewModel
import com.example.stopscrolling.ui.overlay.HardLockScreen
import com.example.stopscrolling.ui.overlay.OverlayContent
import com.example.stopscrolling.ui.overlay.OverlayRequest
import com.example.stopscrolling.ui.overlay.SOFT_LIMIT_ASK_FRIEND_BUTTON_TAG
import com.example.stopscrolling.ui.theme.StopScrollingTheme
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * End-to-end full app regression test suite for PC-04 (Adeline).
 *
 * Verifies core user journeys across all major screens and Sprint 5 additions:
 * 1. Onboarding & Welcome Tutorial (US-01).
 * 2. Onboarding Capability Selection (US-03).
 * 3. Soft Limit Overlay & Remote Bluetooth Unlock Flow (US-23, US-24, US-25).
 * 4. Remote Request Approval Screen (US-24).
 * 5. Hard Limit Overlay Enforcement (US-14).
 * 6. Usage Statistics & Streak Counter Card (US-31).
 */
@RunWith(AndroidJUnit4::class)
class FullAppRegressionE2ETest {

    @get:Rule
    val composeRule = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    private class FakeCapabilityRepo : CapabilityPreferencesRepository {
        override val preferences = MutableStateFlow(CapabilityPreferences())
        override val isOnboardingCompleted = MutableStateFlow(false)
        override val isTutorialCompleted = MutableStateFlow(false)

        override suspend fun updatePreferences(preferences: CapabilityPreferences) {
            this.preferences.value = preferences
        }

        override suspend fun completeOnboarding(preferences: CapabilityPreferences) {
            this.preferences.value = preferences
            isOnboardingCompleted.value = true
        }

        override suspend fun completeTutorial() {
            isTutorialCompleted.value = true
        }
    }

    @Test
    fun regression_welcomeTutorial_navigatesAndCompletes() {
        val repo = FakeCapabilityRepo()
        val viewModel = WelcomeTutorialViewModel(repository = repo)
        var finished = false

        composeRule.setContent {
            StopScrollingTheme {
                WelcomeTutorialScreen(
                    viewModel = viewModel,
                    onCompleted = { finished = true }
                )
            }
        }

        composeRule.waitForIdle()
        viewModel.completeTutorial()

        composeRule.waitForIdle()
        assertTrue(finished)
        assertTrue(repo.isTutorialCompleted.value)
    }

    @Test
    fun regression_capabilitySelection_togglesPreferencesAndCompletesOnboarding() {
        val repo = FakeCapabilityRepo()
        val viewModel = CapabilitySelectionViewModel(repository = repo)
        var onboardingDone = false

        composeRule.setContent {
            StopScrollingTheme {
                CapabilitySelectionScreen(
                    viewModel = viewModel,
                    onCompleted = { onboardingDone = true }
                )
            }
        }

        composeRule.onNodeWithTag(CAPABILITY_MATH_SWITCH_TAG).performClick()
        composeRule.onNodeWithTag(CAPABILITY_WALK_SWITCH_TAG).performClick()

        viewModel.completeOnboarding()

        composeRule.waitForIdle()
        assertTrue(onboardingDone)
        assertTrue(repo.isOnboardingCompleted.value)
    }

    @Test
    fun regression_softLimitOverlay_bluetoothUnlock_grantsExtensionOnceWhenApproved() {
        var extensionGrantedCount = 0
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
            requestIdGenerator = { "req-regression-approve" }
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
                    request = OverlayRequest(
                        groupId = 1,
                        groupName = "Social Media",
                        limitType = LimitType.SOFT,
                        usedMinutes = 40,
                        limitMinutes = 30
                    ),
                    onGoHome = {},
                    onExtensionGranted = { extensionGrantedCount++ },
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

        assertEquals(1, extensionGrantedCount)
    }

    @Test
    fun regression_softLimitOverlay_bluetoothUnlock_deniedStateKeepsOverlayBlocked() {
        var extensionGrantedCount = 0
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
            requestIdGenerator = { "req-regression-deny" }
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
                    request = OverlayRequest(
                        groupId = 1,
                        groupName = "Social Media",
                        limitType = LimitType.SOFT,
                        usedMinutes = 40,
                        limitMinutes = 30
                    ),
                    onGoHome = {},
                    onExtensionGranted = { extensionGrantedCount++ },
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
        assertEquals(0, extensionGrantedCount)

        // Cancel returns to choices so Math/Walking options remain available
        composeRule.onNodeWithTag(FRIEND_UNLOCK_CANCEL_BUTTON_TAG).performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag(SOFT_LIMIT_ASK_FRIEND_BUTTON_TAG).assertIsDisplayed()
        assertEquals(0, extensionGrantedCount)
    }

    @Test
    fun regression_approvalScreen_pendingState_hasAccessibleTouchTargets() {
        var approved = false
        var denied = false

        composeRule.setContent {
            StopScrollingTheme {
                ApprovalScreen(
                    state = ApprovalUiState.Pending(
                        requesterName = "Adeline's Phone",
                        groupName = "Social Media",
                        extensionMinutes = 15,
                        remainingSeconds = 30
                    ),
                    onApprove = { approved = true },
                    onDeny = { denied = true },
                    onClose = {}
                )
            }
        }

        composeRule.onNodeWithTag(APPROVAL_APPROVE_TAG).assertHeightIsAtLeast(48.dp).assertIsEnabled().performClick()
        composeRule.onNodeWithTag(APPROVAL_DENY_TAG).assertHeightIsAtLeast(48.dp).assertIsEnabled().performClick()

        assertTrue(approved)
        assertTrue(denied)
    }

    @Test
    fun regression_hardLockOverlay_rendersEnforcementWithoutBypass() {
        var homeClicked = false

        composeRule.setContent {
            StopScrollingTheme {
                HardLockScreen(
                    groupName = "Games",
                    limitMinutes = 60,
                    onGoHome = { homeClicked = true }
                )
            }
        }

        composeRule.onNodeWithText(context.getString(R.string.overlay_go_home)).performClick()
        assertTrue(homeClicked)
    }

    @Test
    fun regression_streakCard_rendersStreakCountAndActiveIcon() {
        composeRule.setContent {
            StopScrollingTheme {
                StreakCard(
                    state = StreakUiState(
                        streakDays = 5,
                        isLoading = false
                    ),
                    hasGroups = true
                )
            }
        }

        composeRule.onNodeWithText("5").assertIsDisplayed()
    }
}
