package com.example.stopscrolling.ui.onboarding

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.stopscrolling.StopScrollingApp
import com.example.stopscrolling.data.repository.CapabilityPreferencesRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * UI state for the welcome tutorial (US-01).
 */
data class WelcomeTutorialUiState(
    val currentPage: Int = 0,
    val isLoading: Boolean = true,
    val isSaving: Boolean = false,
    val isCompleted: Boolean = false,
    val hasError: Boolean = false
)

class WelcomeTutorialViewModel(
    private val repository: CapabilityPreferencesRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        WelcomeTutorialUiState()
    )

    val uiState = _uiState.asStateFlow()

    init {
        loadTutorialStatus()
    }

    /**
     * Checks whether the tutorial has already been completed
     * or skipped, including users from previous app versions.
     */
    fun loadTutorialStatus() {
        if (_uiState.value.isSaving ||
            _uiState.value.isCompleted
        ) return

        _uiState.update {
            it.copy(
                isLoading = true,
                hasError = false
            )
        }

        viewModelScope.launch {
            try {
                val completed =
                    repository.isTutorialCompleted.first()

                _uiState.update {
                    it.copy(
                        isLoading = false,
                        isCompleted = completed
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        hasError = true
                    )
                }
            }
        }
    }

    /**
     * Moves to the next tutorial page.
     */
    fun nextPage() {
        _uiState.update { state ->
            if (
                state.isLoading ||
                state.isSaving ||
                state.isCompleted ||
                state.hasError ||
                state.currentPage >= PAGE_COUNT - 1
            ) {
                state
            } else {
                state.copy(
                    currentPage = state.currentPage + 1
                )
            }
        }
    }

    /**
     * Moves to the previous tutorial page.
     */
    fun previousPage() {
        _uiState.update { state ->
            if (
                state.isLoading ||
                state.isSaving ||
                state.isCompleted ||
                state.hasError ||
                state.currentPage <= 0
            ) {
                state
            } else {
                state.copy(
                    currentPage = state.currentPage - 1
                )
            }
        }
    }

    /**
     * Persists tutorial completion when the user selects
     * Get Started or Skip.
     */
    fun completeTutorial() {
        val currentState = _uiState.value

        if (
            currentState.isLoading ||
            currentState.isSaving ||
            currentState.isCompleted ||
            currentState.hasError
        ) return

        _uiState.update {
            it.copy(
                isSaving = true,
                hasError = false
            )
        }

        viewModelScope.launch {
            try {
                repository.completeTutorial()

                _uiState.update {
                    it.copy(
                        isSaving = false,
                        isCompleted = true
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isSaving = false,
                        hasError = true
                    )
                }
            }
        }
    }

    companion object {

        const val PAGE_COUNT = 3

        val Factory: ViewModelProvider.Factory =
            viewModelFactory {
                initializer {
                    val application = this[
                        ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY
                    ] as StopScrollingApp

                    WelcomeTutorialViewModel(
                        application.capabilityPreferencesRepository
                    )
                }
            }
    }
}