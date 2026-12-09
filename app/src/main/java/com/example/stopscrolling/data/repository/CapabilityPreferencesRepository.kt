package com.example.stopscrolling.data.repository

import com.example.stopscrolling.data.CapabilityPreferences
import kotlinx.coroutines.flow.Flow

/**
 * Repository for reading and updating the user's capabilities
 * and onboarding progress.
 */
interface CapabilityPreferencesRepository {

    /**
     * Observes the saved capability preferences.
     */
    val preferences: Flow<CapabilityPreferences>

    /**
     * Observes whether capability onboarding has been completed.
     */
    val isOnboardingCompleted: Flow<Boolean>

    /**
     * US-01: Observes whether the welcome tutorial
     * has been completed or skipped.
     */
    val isTutorialCompleted: Flow<Boolean>

    /**
     * Saves the user's capability preferences.
     */
    suspend fun updatePreferences(
        preferences: CapabilityPreferences
    )

    /**
     * Saves capability preferences and completes onboarding.
     */
    suspend fun completeOnboarding(
        preferences: CapabilityPreferences
    )

    /**
     * US-01: Marks the welcome tutorial as completed or skipped.
     */
    suspend fun completeTutorial()
}