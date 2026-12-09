package com.example.stopscrolling.ui.approval

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.stopscrolling.friendrequest.DecisionResult
import com.example.stopscrolling.friendrequest.IncomingUnlockRequestRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** What the approval screen shows (US-24). */
sealed interface ApprovalUiState {

    data object Loading : ApprovalUiState

    /* The request waits for the answer of the user. */
    data class Pending(
        val requesterName: String?,
        val groupName: String,
        val extensionMinutes: Int,
        val remainingSeconds: Int,
        val isSending: Boolean = false
    ) : ApprovalUiState

    /* The answer was sent: [approved] is true for Approve and false for Deny. */
    data class Done(val approved: Boolean) : ApprovalUiState

    data object SendFailed : ApprovalUiState

    data object Expired : ApprovalUiState

    /* The request was already answered, or it never existed. */
    data object NotFound : ApprovalUiState
}

/**
 * ViewModel of the approval screen (US-24). It shows the request with id [requestId] and sends
 * the answer of the user through [IncomingUnlockRequestRepository].
 *
 * The screen calls [refresh] every second, so that the time left goes down and a request that
 * expires is not shown as if it could still be answered.
 */
class ApprovalViewModel(
    private val repository: IncomingUnlockRequestRepository,
    private val requestId: String?
) : ViewModel() {

    private val _uiState = MutableStateFlow<ApprovalUiState>(ApprovalUiState.Loading)
    val uiState: StateFlow<ApprovalUiState> = _uiState.asStateFlow()

    init {
        refresh()
    }

    /* Reads the request again: updates the time left, or detects that it expired. */
    fun refresh() {
        val current = _uiState.value

        // After the answer, nothing changes anymore. While it is sent, we wait for the result.
        if (current is ApprovalUiState.Done ||
            current is ApprovalUiState.SendFailed ||
            current is ApprovalUiState.Expired ||
            current is ApprovalUiState.NotFound ||
            (current is ApprovalUiState.Pending && current.isSending)
        ) {
            return
        }

        val request = requestId?.let { repository.find(it) }

        _uiState.value = when {
            // It was shown before, and now it is gone: the time is over
            request == null && current is ApprovalUiState.Pending -> ApprovalUiState.Expired
            request == null -> ApprovalUiState.NotFound
            else -> ApprovalUiState.Pending(
                requesterName = request.requesterName,
                groupName = request.payload.groupName,
                extensionMinutes = request.payload.extensionMinutes,
                remainingSeconds = secondsLeft(repository.remainingMillis(request))
            )
        }
    }

    fun approve() = decide(approve = true)

    fun deny() = decide(approve = false)

    private fun decide(approve: Boolean) {
        val current = _uiState.value
        val id = requestId

        // Only one answer: a second tap, or a tap after the end, does nothing
        if (id == null || current !is ApprovalUiState.Pending || current.isSending) return

        _uiState.value = current.copy(isSending = true)

        viewModelScope.launch {
            _uiState.value = when (val result = repository.decide(id, approve)) {
                is DecisionResult.Sent -> ApprovalUiState.Done(approved = result.approved)
                DecisionResult.SendFailed -> ApprovalUiState.SendFailed
                DecisionResult.Expired -> ApprovalUiState.Expired
                DecisionResult.NotFound -> ApprovalUiState.NotFound
            }
        }
    }

    // Rounded up: with 400 ms left the user still sees "1 second", not "0"
    private fun secondsLeft(millis: Long): Int = ((millis + 999L) / 1000L).toInt()

    companion object {
        fun factory(
            repository: IncomingUnlockRequestRepository,
            requestId: String?
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer { ApprovalViewModel(repository, requestId) }
        }
    }
}
