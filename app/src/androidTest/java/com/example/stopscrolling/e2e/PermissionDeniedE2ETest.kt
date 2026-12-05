package com.example.stopscrolling.e2e

import androidx.compose.material3.Text
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.stopscrolling.R
import com.example.stopscrolling.challenge.ChallengeRegistry
import com.example.stopscrolling.challenge.ChallengeType
import com.example.stopscrolling.data.CapabilityPreferences
import com.example.stopscrolling.data.LimitType
import com.example.stopscrolling.permission.ChallengePermissionChecker
import com.example.stopscrolling.permission.ChallengePermissions
import com.example.stopscrolling.ui.overlay.EXTENSION_MINUTES
import com.example.stopscrolling.ui.overlay.OverlayContent
import com.example.stopscrolling.ui.overlay.OverlayRequest
import com.example.stopscrolling.ui.theme.StopScrollingTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PermissionDeniedE2ETest {

    @get:Rule
    val composeRule = createComposeRule()

    private val context =
        InstrumentationRegistry.getInstrumentation().targetContext

    // Simulates the Android permission state.
    private class TestPermissionChecker(
        private val walkingGranted: Boolean
    ) : ChallengePermissionChecker {

        override fun permissionFor(
            type: ChallengeType
        ): String? {
            return ChallengePermissions.permissionToRequest(
                type = type,
                sdkInt = 35
            )
        }

        override fun isGranted(
            type: ChallengeType
        ): Boolean {
            return permissionFor(type) == null ||
                    walkingGranted
        }
    }

    private fun showOverlay(
        preferences: CapabilityPreferences,
        walkingGranted: Boolean
    ): List<ChallengeType> {

        val checker = TestPermissionChecker(
            walkingGranted = walkingGranted
        )

        // Simulate both challenges being implemented
        // until US-20 is integrated into the main branch.
        val availableChallenges =
            ChallengeRegistry.availableChallenges(
                preferences = preferences,
                isPermissionGranted = checker::isGranted,
                implemented = setOf(
                    ChallengeType.MATH,
                    ChallengeType.WALKING
                )
            )

        composeRule.setContent {
            StopScrollingTheme {
                OverlayContent(
                    request = OverlayRequest(
                        groupId = 1,
                        groupName = "Social Media",
                        limitType = LimitType.SOFT,
                        usedMinutes = 65,
                        limitMinutes = 60
                    ),
                    onGoHome = {},
                    onExtensionGranted = {},
                    availableChallenges = availableChallenges,
                    challengeContent = { type, _, _ ->
                        when (type) {
                            ChallengeType.MATH ->
                                Text("Test Math Challenge")

                            ChallengeType.WALKING ->
                                Text("Test Walking Challenge")
                        }
                    }
                )
            }
        }

        val extendLabel =
            context.resources.getQuantityString(
                R.plurals.overlay_soft_extend,
                EXTENSION_MINUTES,
                EXTENSION_MINUTES
            )

        composeRule.onNodeWithText(extendLabel)
            .performClick()

        return availableChallenges
    }

    @Test
    fun bothEnabled_permissionGranted_showsChallengeChoice() {

        val available = showOverlay(
            preferences = CapabilityPreferences(
                canWalk = true,
                canDoMentalArithmetic = true
            ),
            walkingGranted = true
        )

        assertEquals(
            setOf(
                ChallengeType.MATH,
                ChallengeType.WALKING
            ),
            available.toSet()
        )

        composeRule.onNodeWithText(
            context.getString(R.string.challenge_choice_title)
        ).assertIsDisplayed()

        composeRule.onNodeWithText(
            context.getString(R.string.challenge_math_option)
        ).assertIsDisplayed()

        composeRule.onNodeWithText(
            context.getString(R.string.challenge_walking_option)
        ).assertIsDisplayed()
    }

    @Test
    fun bothEnabled_permissionDenied_opensMathChallenge() {

        val available = showOverlay(
            preferences = CapabilityPreferences(
                canWalk = true,
                canDoMentalArithmetic = true
            ),
            walkingGranted = false
        )

        assertEquals(
            listOf(ChallengeType.MATH),
            available
        )

        composeRule.onNodeWithText(
            "Test Math Challenge"
        ).assertIsDisplayed()

        composeRule.onNodeWithText(
            "Test Walking Challenge"
        ).assertDoesNotExist()

        composeRule.onNodeWithText(
            context.getString(R.string.challenge_choice_title)
        ).assertDoesNotExist()
    }

    @Test
    fun walkingOnly_permissionDenied_showsNoChallengeAvailable() {

        val available = showOverlay(
            preferences = CapabilityPreferences(
                canWalk = true,
                canDoMentalArithmetic = false
            ),
            walkingGranted = false
        )

        assertEquals(
            emptyList<ChallengeType>(),
            available
        )

        composeRule.onNodeWithText(
            context.getString(R.string.challenge_none_title)
        ).assertIsDisplayed()

        composeRule.onNodeWithText(
            context.getString(R.string.challenge_none_message)
        ).assertIsDisplayed()

        composeRule.onNodeWithText(
            "Test Walking Challenge"
        ).assertDoesNotExist()

        composeRule.onNodeWithText(
            "Test Math Challenge"
        ).assertDoesNotExist()

        // Verify that the user can return to the soft limit screen.
        composeRule.onNodeWithText(
            context.getString(R.string.back)
        ).performClick()

        val extendLabel =
            context.resources.getQuantityString(
                R.plurals.overlay_soft_extend,
                EXTENSION_MINUTES,
                EXTENSION_MINUTES
            )

        composeRule.onNodeWithText(extendLabel)
            .assertIsDisplayed()
    }

    @Test
    fun walkingOnly_permissionGranted_opensWalkingChallenge() {

        val available = showOverlay(
            preferences = CapabilityPreferences(
                canWalk = true,
                canDoMentalArithmetic = false
            ),
            walkingGranted = true
        )

        assertEquals(
            listOf(ChallengeType.WALKING),
            available
        )

        composeRule.onNodeWithText(
            "Test Walking Challenge"
        ).assertIsDisplayed()

        composeRule.onNodeWithText(
            "Test Math Challenge"
        ).assertDoesNotExist()
    }
}