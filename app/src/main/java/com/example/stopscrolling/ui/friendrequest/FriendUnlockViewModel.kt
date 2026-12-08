package com.example.stopscrolling.ui.friendrequest

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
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
 * Hosted inside the WindowManager soft-limit overlay (where [onCleared] is not invoked),
 * so both the state collector and the active request coroutine are explicitly cancelled
 * inside [cancelRequest] when the user cancels or the composable leaves composition.
 */
class FriendUnlockViewModel(
    private val requestManager: FriendUnlockRequestManager,
    private val partnerName: String,
    private val partnerAddress: String,
    private val groupName: String,
    private val extensionMinutes: Int = FriendUnlockConfig.REQUESTED_EXTENSION_MINUTES
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        requestManager.state.value.toUiState(
            partnerName = partnerName,
            groupName = groupName,
            extensionMinutes = extensionMinutes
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

    private fun launchRequest() {
        requestJob?.cancel()
        collectJob?.cancel()

        collectJob = viewModelScope.launch {
            requestManager.state.collect { managerState ->
                _uiState.value = managerState.toUiState(
                    partnerName = partnerName,
                    groupName = groupName,
                    extensionMinutes = extensionMinutes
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

    /** Cancels any active request and state collector, then resets UI state to Idle. */
    fun cancelRequest() {
        requestJob?.cancel()
        requestJob = null
        collectJob?.cancel()
        collectJob = null
        requestManager.reset()
        _uiState.value = FriendUnlockState.Idle.toUiState(
            partnerName = partnerName,
            groupName = groupName,
            extensionMinutes = extensionMinutes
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
}

internal fun FriendUnlockState.toUiState(
    partnerName: String,
    groupName: String,
    extensionMinutes: Int = FriendUnlockConfig.REQUESTED_EXTENSION_MINUTES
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
        extensionMinutes = extensionMinutes,
        status = status
    )
}