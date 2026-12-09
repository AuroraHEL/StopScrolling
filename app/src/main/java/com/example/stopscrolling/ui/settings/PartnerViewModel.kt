package com.example.stopscrolling.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.stopscrolling.StopScrollingApp
import com.example.stopscrolling.bluetooth.AndroidPairedDevices
import com.example.stopscrolling.bluetooth.PairedDevice
import com.example.stopscrolling.bluetooth.PairedDevicesProvider
import com.example.stopscrolling.data.TrustedPartner
import com.example.stopscrolling.data.repository.TrustedPartnerRepository
import com.example.stopscrolling.permission.PermissionStatus
import com.example.stopscrolling.permission.PermissionStatusRules
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class PartnerUiState(
    // true until the saved partner is read
    val isLoading: Boolean = true,
    // the saved partner, or null if the user has not chosen one
    val partner: TrustedPartner? = null,
    val status: PartnerPickerStatus = PartnerPickerStatus.NO_PAIRED_DEVICES,
    // state of the Bluetooth permission (like the walking permission of US-04)
    val permission: PermissionStatus = PermissionStatus.NOT_NEEDED,
    val pairedDevices: List<PairedDevice> = emptyList(),
    // the short explanation shown before the system permission question
    val showPermissionExplanation: Boolean = false,
    val hasError: Boolean = false
)

/*
 * Trusted partner section of the settings (US-26): the user chooses one of the
 * paired phones. The choice is saved at once and stays after the app is closed.
 *
 * The Bluetooth permission is asked here, when the user needs the list of paired
 * phones, with the same steps as the walking permission (US-04).
 */
class PartnerViewModel(
    private val repository: TrustedPartnerRepository,
    private val bluetooth: PairedDevicesProvider
) : ViewModel() {

    private val _uiState = MutableStateFlow(PartnerUiState())
    val uiState: StateFlow<PartnerUiState> = _uiState.asStateFlow()

    init {
        refresh()

        // The screen always shows what is saved
        viewModelScope.launch {
            repository.partner
                .catch {
                    _uiState.update {
                        it.copy(isLoading = false, hasError = true)
                    }
                }
                .collect { saved ->
                    _uiState.update {
                        it.copy(partner = saved, isLoading = false)
                    }
                }
        }
    }

    /* The permission to ask before listing the paired phones, or null if none is needed. */
    fun permissionToRequest(): String? = bluetooth.permissionToRequest()

    /*
     * Looks at Bluetooth again: the permission, Bluetooth on or off and the paired phones.
     * Called every time the screen is shown, because the user may have used the
     * Android settings to pair a phone or to turn Bluetooth on.
     */
    fun refresh() {
        val needed = permissionToRequest() != null

        reload(
            PermissionStatusRules.statusOnRefresh(
                needed = needed,
                granted = bluetooth.isPermissionGranted(),
                previous = _uiState.value.permission
            )
        )
    }

    /* The user pressed "Allow" or "Try again": explain first, then ask. */
    fun requestPermission() {
        if (PermissionStatusRules.canAsk(_uiState.value.permission)) {
            _uiState.update { it.copy(showPermissionExplanation = true) }
        }
    }

    fun dismissPermissionExplanation() {
        _uiState.update { it.copy(showPermissionExplanation = false) }
    }

    /*
     * Called with the answer of the system permission question.
     * [shouldShowRationale] is what Android says right after the answer.
     */
    fun onPermissionResult(granted: Boolean, shouldShowRationale: Boolean) {
        reload(
            PermissionStatusRules.statusAfterRequest(
                granted = granted,
                shouldShowRationale = shouldShowRationale
            )
        )
    }

    /* Saves [device] as the trusted partner. It replaces the old one. */
    fun choosePartner(device: PairedDevice) {
        save { repository.savePartner(TrustedPartner(device.name, device.address)) }
    }

    /* Removes the trusted partner. */
    fun removePartner() {
        save { repository.clearPartner() }
    }

    private fun reload(permission: PermissionStatus) {
        val hasBluetooth = bluetooth.hasBluetooth()
        val bluetoothOn = hasBluetooth && bluetooth.isBluetoothOn()
        val canList = hasBluetooth &&
            bluetoothOn &&
            (permission == PermissionStatus.GRANTED || permission == PermissionStatus.NOT_NEEDED)

        val devices = if (canList) bluetooth.pairedDevices() else emptyList()

        _uiState.update {
            it.copy(
                permission = permission,
                pairedDevices = devices,
                status = PartnerPickerRules.statusOf(
                    hasBluetooth = hasBluetooth,
                    permission = permission,
                    bluetoothOn = bluetoothOn,
                    pairedCount = devices.size
                )
            )
        }
    }

    private fun save(action: suspend () -> Unit) {
        _uiState.update { it.copy(hasError = false) }

        viewModelScope.launch {
            try {
                action()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _uiState.update { it.copy(hasError = true) }
            }
        }
    }

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val application = this[
                    ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY
                ] as StopScrollingApp

                PartnerViewModel(
                    repository = application.trustedPartnerRepository,
                    bluetooth = AndroidPairedDevices.from(application)
                )
            }
        }
    }
}
