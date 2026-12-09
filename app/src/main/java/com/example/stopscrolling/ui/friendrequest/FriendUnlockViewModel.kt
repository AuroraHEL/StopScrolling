package com.example.stopscrolling.ui.friendrequest

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.stopscrolling.friendrequest.FriendUnlockConfig
import com.example.stopscrolling.friendrequest.FriendUnlockError
import com.example.stopscrolling.friendrequest.FriendUnlockRequestManager
import com.example.stopscrolling.friendrequest.FriendUnlockState
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Display status of [FriendUnlockScreen] (US-23 / US-25).
 */
sealed interface FriendUnlockUiStatus {
    data object Idle : FriendUnlockUiStatus
    data object Waiting : FriendUnlockUiStatus
    data class Approved(val requestId: String) : FriendUnlockUiStatus
    data object Denied : FriendUnlockUiStatus
    data class Error(val error: FriendUnlockError) : FriendUnlockUiStatus
}

/**
 * Immutable UI state for [FriendUnlockScreen] (US-23 / US-25).
 */
data class FriendUnlockUiState(
    val partnerName: String,
    val groupName: String,
    val extensionMinutes: Int = FriendUnlockConfig.REQUESTED_EXTENSION_MINUTES,
    val status: FriendUnlockUiStatus = FriendUnlockUiStatus.Idle
)

/**
 * Coordinates [FriendUnlockRequestManager] with [FriendUnlockScreen] (US-23 / US-25).
 *
 * When created via [factory] inside a [androidx.lifecycle.ViewModelStoreOwner] such as
 * OverlayHost, [onCleared] cancels any active request and state collector when the store
 * is cleared. [cancelRequest] also performs explicit cleanup when the user cancels or
 * when the composable leaves composition (for example if instantiated with `remember`).
 */
class FriendUnlockViewModel(
    private val requestManager: FriendUnlockRequestManager,
    private val partnerName: String,
    private val partnerAddress: String,
    private val groupName: String
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        requestManager.state.value.toUiState(
            partnerName = partnerName,
            groupName = groupName
        )
    )
    val uiState: StateFlow<FriendUnlockUiState> = _uiState.asStateFlow()

    private var collectJob: Job? = null
    private var requestJob: Job? = null

    /** Sends an unlock request to the paired partner unless one is already in progress. */
    fun startRequest() {
        if (_uiState.value.status == FriendUnlockUiStatus.Waiting) {
            return
        }
        launchRequest()
    }

    /** Retries sending a fresh unlock request after a timeout or connection failure. */
    fun retryRequest() {
        launchRequest()
    }

    /** Cancels any active request and state collector, then resets UI state to Idle. */
    fun cancelRequest() {
        requestJob?.cancel()
        requestJob = null
        collectJob?.cancel()
        collectJob = null
        requestManager.reset()
        _uiState.value = FriendUnlockState.Idle.toUiState(
            partnerName = partnerName,
            groupName = groupName
        )
    }

    /**
     * Returns true at most once per approved request ID (US-25) so the +15 min extension
     * can never be granted twice for the same approval.
     */
    fun consumeApprovalIfNeeded(): Boolean {
        val status = _uiState.value.status
        if (status !is FriendUnlockUiStatus.Approved) {
            return false
        }
        return requestManager.consumeApprovalForExtension(status.requestId)
    }

    override fun onCleared() {
        requestJob?.cancel()
        requestJob = null
        collectJob?.cancel()
        collectJob = null
        requestManager.reset()
        super.onCleared()
    }

    private fun launchRequest() {
        requestJob?.cancel()
        collectJob?.cancel()

        collectJob = viewModelScope.launch {
            requestManager.state.collect { managerState ->
                _uiState.value = managerState.toUiState(
                    partnerName = partnerName,
                    groupName = groupName
                )
            }
        }

        requestJob = viewModelScope.launch {
            requestManager.sendRequest(
                partnerAddress = partnerAddress,
                groupName = groupName
            )
        }
    }

    companion object {
        fun factory(
            requestManager: FriendUnlockRequestManager,
            partnerName: String,
            partnerAddress: String,
            groupName: String
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                FriendUnlockViewModel(
                    requestManager = requestManager,
                    partnerName = partnerName,
                    partnerAddress = partnerAddress,
                    groupName = groupName
                )
            }
        }
    }
}

internal fun FriendUnlockState.toUiState(
    partnerName: String,
    groupName: String
): FriendUnlockUiState {
    val status = when (this) {
        FriendUnlockState.Idle -> FriendUnlockUiStatus.Idle
        is FriendUnlockState.WaitingForResponse -> FriendUnlockUiStatus.Waiting
        is FriendUnlockState.Approved -> FriendUnlockUiStatus.Approved(requestId = requestId)
        is FriendUnlockState.Denied -> FriendUnlockUiStatus.Denied
        is FriendUnlockState.Error -> FriendUnlockUiStatus.Error(error = error)
    }
    return FriendUnlockUiState(
        partnerName = partnerName,
        groupName = groupName,
        extensionMinutes = FriendUnlockConfig.REQUESTED_EXTENSION_MINUTES,
        status = status
    )
}