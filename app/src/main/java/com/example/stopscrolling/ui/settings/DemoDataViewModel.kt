package com.example.stopscrolling.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.stopscrolling.StopScrollingApp
import com.example.stopscrolling.demo.DemoDataSeeder
import com.example.stopscrolling.demo.DemoSeedResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** What the demo data section shows (PC-06). */
data class DemoDataUiState(
    val isSeeding: Boolean = false,
    /* The result of the last time that the demo data was loaded, or null. */
    val result: DemoSeedResult? = null,
    val hasError: Boolean = false
)

/**
 * ViewModel of the demo data section of the Settings (PC-06).
 * [seed] puts the sample data in the app (see [DemoDataSeeder]).
 */
class DemoDataViewModel(
    private val seed: suspend () -> DemoSeedResult
) : ViewModel() {

    private val _uiState = MutableStateFlow(DemoDataUiState())
    val uiState: StateFlow<DemoDataUiState> = _uiState.asStateFlow()

    /* Loads the demo data. A second tap while it is loading does nothing. */
    fun loadDemoData() {
        if (_uiState.value.isSeeding) return

        _uiState.update { it.copy(isSeeding = true, hasError = false) }

        viewModelScope.launch {
            try {
                val result = seed()
                _uiState.update { it.copy(isSeeding = false, result = result, hasError = false) }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _uiState.update { it.copy(isSeeding = false, result = null, hasError = true) }
            }
        }
    }

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as StopScrollingApp

                val seeder = DemoDataSeeder(
                    dailyUsageRepository = app.dailyUsageRepository,
                    appGroupRepository = app.appGroupRepository,
                    // The apps that can be opened, by name, without this app
                    installedPackages = {
                        app.installedAppsRepository.getInstalledApps()
                            .sortedBy { it.name.lowercase() }
                            .map { it.packageName }
                            .filter { it != app.packageName }
                    }
                )

                DemoDataViewModel(seed = seeder::seed)
            }
        }
    }
}
