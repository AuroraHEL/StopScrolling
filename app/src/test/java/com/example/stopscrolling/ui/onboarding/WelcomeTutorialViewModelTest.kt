package com.example.stopscrolling.ui.onboarding

import com.example.stopscrolling.data.CapabilityPreferences
import com.example.stopscrolling.data.repository.CapabilityPreferencesRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

/**
 * Unit tests for the welcome tutorial (US-01).
 */
@OptIn(ExperimentalCoroutinesApi::class)
class WelcomeTutorialViewModelTest {

    private val testDispatcher = StandardTestDispatcher()

    private lateinit var repository: FakeCapabilityRepository
    private lateinit var viewModel: WelcomeTutorialViewModel

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
        repository = FakeCapabilityRepository()
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `new user starts on the first tutorial page`() = runTest {
        viewModel = WelcomeTutorialViewModel(repository)
        advanceUntilIdle()

        val state = viewModel.uiState.value

        assertEquals(0, state.currentPage)
        assertFalse(state.isLoading)
        assertFalse(state.isSaving)
        assertFalse(state.isCompleted)
        assertFalse(state.hasError)
    }

    @Test
    fun `next moves to the next tutorial page`() = runTest {
        viewModel = WelcomeTutorialViewModel(repository)
        advanceUntilIdle()

        viewModel.nextPage()
        assertEquals(1, viewModel.uiState.value.currentPage)

        viewModel.nextPage()
        assertEquals(2, viewModel.uiState.value.currentPage)
    }

    @Test
    fun `next cannot move beyond the last page`() = runTest {
        viewModel = WelcomeTutorialViewModel(repository)
        advanceUntilIdle()

        repeat(5) {
            viewModel.nextPage()
        }

        assertEquals(
            WelcomeTutorialViewModel.PAGE_COUNT - 1,
            viewModel.uiState.value.currentPage
        )
    }

    @Test
    fun `back moves to the previous tutorial page`() = runTest {
        viewModel = WelcomeTutorialViewModel(repository)
        advanceUntilIdle()

        viewModel.nextPage()
        viewModel.nextPage()

        viewModel.previousPage()
        assertEquals(1, viewModel.uiState.value.currentPage)

        viewModel.previousPage()
        assertEquals(0, viewModel.uiState.value.currentPage)
    }

    @Test
    fun `back cannot move before the first page`() = runTest {
        viewModel = WelcomeTutorialViewModel(repository)
        advanceUntilIdle()

        viewModel.previousPage()

        assertEquals(0, viewModel.uiState.value.currentPage)
    }

    @Test
    fun `get started saves tutorial completion`() = runTest {
        viewModel = WelcomeTutorialViewModel(repository)
        advanceUntilIdle()

        viewModel.nextPage()
        viewModel.nextPage()

        viewModel.completeTutorial()
        advanceUntilIdle()

        assertTrue(repository.tutorialCompleted.value)
        assertTrue(viewModel.uiState.value.isCompleted)
        assertFalse(viewModel.uiState.value.isSaving)
        assertFalse(viewModel.uiState.value.hasError)
    }

    @Test
    fun `skip completes the tutorial from the first page`() = runTest {
        viewModel = WelcomeTutorialViewModel(repository)
        advanceUntilIdle()

        viewModel.completeTutorial()
        advanceUntilIdle()

        assertTrue(repository.tutorialCompleted.value)
        assertTrue(viewModel.uiState.value.isCompleted)
    }

    @Test
    fun `skip completes the tutorial from the second page`() = runTest {
        viewModel = WelcomeTutorialViewModel(repository)
        advanceUntilIdle()

        viewModel.nextPage()
        viewModel.completeTutorial()
        advanceUntilIdle()

        assertTrue(repository.tutorialCompleted.value)
        assertTrue(viewModel.uiState.value.isCompleted)
    }

    @Test
    fun `completed tutorial is recognized by a new ViewModel`() = runTest {
        viewModel = WelcomeTutorialViewModel(repository)
        advanceUntilIdle()

        viewModel.completeTutorial()
        advanceUntilIdle()

        val newViewModel = WelcomeTutorialViewModel(repository)
        advanceUntilIdle()

        assertTrue(newViewModel.uiState.value.isCompleted)
        assertFalse(newViewModel.uiState.value.isLoading)
    }

    @Test
    fun `existing user with completed onboarding skips tutorial`() = runTest {
        repository.completeOnboarding(CapabilityPreferences())

        viewModel = WelcomeTutorialViewModel(repository)
        advanceUntilIdle()

        assertFalse(repository.tutorialCompleted.value)
        assertTrue(repository.isOnboardingCompleted.value)
        assertTrue(viewModel.uiState.value.isCompleted)
        assertFalse(viewModel.uiState.value.isLoading)
    }

    @Test
    fun `completing tutorial does not complete capability onboarding`() = runTest {
        viewModel = WelcomeTutorialViewModel(repository)
        advanceUntilIdle()

        viewModel.completeTutorial()
        advanceUntilIdle()

        assertTrue(repository.tutorialCompleted.value)
        assertFalse(repository.isOnboardingCompleted.value)
    }

    @Test
    fun `completing tutorial preserves capability preferences`() = runTest {
        val originalPreferences = CapabilityPreferences(
            canWalk = false,
            canDoMentalArithmetic = true
        )

        repository.updatePreferences(originalPreferences)

        viewModel = WelcomeTutorialViewModel(repository)
        advanceUntilIdle()

        viewModel.completeTutorial()
        advanceUntilIdle()

        assertEquals(
            originalPreferences,
            repository.preferences.value
        )
    }

    @Test
    fun `navigation is ignored while loading`() = runTest {
        viewModel = WelcomeTutorialViewModel(repository)

        viewModel.nextPage()
        viewModel.previousPage()
        viewModel.completeTutorial()

        assertEquals(0, viewModel.uiState.value.currentPage)
        assertFalse(repository.tutorialCompleted.value)

        advanceUntilIdle()

        assertFalse(viewModel.uiState.value.isCompleted)
    }

    @Test
    fun `saving failure updates error state`() = runTest {
        viewModel = WelcomeTutorialViewModel(repository)
        advanceUntilIdle()

        repository.shouldFail = true

        viewModel.completeTutorial()
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.hasError)
        assertFalse(viewModel.uiState.value.isSaving)
        assertFalse(viewModel.uiState.value.isCompleted)
        assertFalse(repository.tutorialCompleted.value)
    }

    @Test
    fun `loading failure updates error state`() = runTest {
        repository.shouldFailLoading = true

        viewModel = WelcomeTutorialViewModel(repository)
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.hasError)
        assertFalse(viewModel.uiState.value.isLoading)
        assertFalse(viewModel.uiState.value.isCompleted)
    }

    @Test
    fun `retry recovers from loading failure`() = runTest {
        repository.shouldFailLoading = true

        viewModel = WelcomeTutorialViewModel(repository)
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.hasError)

        repository.shouldFailLoading = false

        viewModel.loadTutorialStatus()
        advanceUntilIdle()

        assertFalse(viewModel.uiState.value.hasError)
        assertFalse(viewModel.uiState.value.isLoading)
        assertFalse(viewModel.uiState.value.isCompleted)
    }

    @Test
    fun `tutorial can be completed after recovering from saving failure`() = runTest {
        viewModel = WelcomeTutorialViewModel(repository)
        advanceUntilIdle()

        repository.shouldFail = true

        viewModel.completeTutorial()
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.hasError)

        repository.shouldFail = false

        viewModel.loadTutorialStatus()
        advanceUntilIdle()

        viewModel.completeTutorial()
        advanceUntilIdle()

        assertTrue(repository.tutorialCompleted.value)
        assertTrue(viewModel.uiState.value.isCompleted)
        assertFalse(viewModel.uiState.value.hasError)
    }

    @Test
    fun `completion is saved only once`() = runTest {
        viewModel = WelcomeTutorialViewModel(repository)
        advanceUntilIdle()

        viewModel.completeTutorial()
        viewModel.completeTutorial()

        advanceUntilIdle()

        viewModel.completeTutorial()
        advanceUntilIdle()

        assertEquals(1, repository.tutorialSaveCount)
        assertTrue(viewModel.uiState.value.isCompleted)
    }

    /**
     * In-memory repository for testing tutorial behavior.
     */
    private class FakeCapabilityRepository :
        CapabilityPreferencesRepository {

        override val preferences =
            MutableStateFlow(CapabilityPreferences())

        override val isOnboardingCompleted =
            MutableStateFlow(false)

        val tutorialCompleted = MutableStateFlow(false)

        var shouldFail = false
        var shouldFailLoading = false
        var tutorialSaveCount = 0

        override val isTutorialCompleted: Flow<Boolean>
            get() = if (shouldFailLoading) {
                flow {
                    throw IllegalStateException("Loading failed")
                }
            } else {
                combine(
                    tutorialCompleted,
                    isOnboardingCompleted
                ) { tutorial, onboarding ->
                    tutorial || onboarding
                }
            }

        override suspend fun updatePreferences(
            preferences: CapabilityPreferences
        ) {
            this.preferences.value = preferences
        }

        override suspend fun completeOnboarding(
            preferences: CapabilityPreferences
        ) {
            this.preferences.value = preferences
            isOnboardingCompleted.value = true
        }

        override suspend fun completeTutorial() {
            if (shouldFail) {
                throw IllegalStateException("Saving failed")
            }

            tutorialSaveCount++
            tutorialCompleted.value = true
        }
    }
}