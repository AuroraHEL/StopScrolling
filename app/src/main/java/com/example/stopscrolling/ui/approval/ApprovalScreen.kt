package com.example.stopscrolling.ui.approval

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.example.stopscrolling.R
import com.example.stopscrolling.ui.theme.StopScrollingTheme
import kotlinx.coroutines.delay

internal const val APPROVAL_APPROVE_TAG = "approval_approve"
internal const val APPROVAL_DENY_TAG = "approval_deny"
internal const val APPROVAL_CLOSE_TAG = "approval_close"
internal const val APPROVAL_STATUS_TAG = "approval_status"

// Big buttons: easy to hit, and above the 48 dp minimum of the accessibility audit
private val BUTTON_MIN_HEIGHT = 56.dp

/**
 * Screen where the user approves or denies the request of a friend (US-24).
 *
 * [onTick] is called every second while the request waits, so that the time left stays right.
 */
@Composable
fun ApprovalScreen(
    state: ApprovalUiState,
    onApprove: () -> Unit,
    onDeny: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    onTick: () -> Unit = {}
) {
    val isWaiting = state is ApprovalUiState.Pending && !state.isSending

    LaunchedEffect(isWaiting) {
        while (isWaiting) {
            delay(1_000L)
            onTick()
        }
    }

    Surface(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .systemBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                text = stringResource(R.string.approval_title),
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.semantics { heading() }
            )

            when (state) {
                ApprovalUiState.Loading -> Unit

                is ApprovalUiState.Pending -> PendingContent(
                    state = state,
                    onApprove = onApprove,
                    onDeny = onDeny
                )

                is ApprovalUiState.Done -> FinalContent(
                    message = stringResource(
                        if (state.approved) {
                            R.string.approval_done_approved
                        } else {
                            R.string.approval_done_denied
                        }
                    ),
                    onClose = onClose
                )

                ApprovalUiState.SendFailed -> FinalContent(
                    message = stringResource(R.string.approval_send_failed),
                    onClose = onClose
                )

                ApprovalUiState.Expired -> FinalContent(
                    message = stringResource(R.string.approval_expired),
                    onClose = onClose
                )

                ApprovalUiState.NotFound -> FinalContent(
                    message = stringResource(R.string.approval_not_found),
                    onClose = onClose
                )
            }
        }
    }
}

@Composable
private fun PendingContent(
    state: ApprovalUiState.Pending,
    onApprove: () -> Unit,
    onDeny: () -> Unit
) {
    val message = if (state.requesterName != null) {
        stringResource(
            R.string.approval_message,
            state.requesterName,
            state.extensionMinutes,
            state.groupName
        )
    } else {
        stringResource(
            R.string.approval_message_unknown_requester,
            state.extensionMinutes,
            state.groupName
        )
    }

    Text(
        text = message,
        style = MaterialTheme.typography.bodyLarge,
        modifier = Modifier.testTag(APPROVAL_STATUS_TAG)
    )

    Text(
        text = stringResource(R.string.approval_remaining, state.remainingSeconds),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )

    Button(
        onClick = onApprove,
        enabled = !state.isSending,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = BUTTON_MIN_HEIGHT)
            .testTag(APPROVAL_APPROVE_TAG)
    ) {
        Text(stringResource(R.string.approval_approve, state.extensionMinutes))
    }

    OutlinedButton(
        onClick = onDeny,
        enabled = !state.isSending,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = BUTTON_MIN_HEIGHT)
            .testTag(APPROVAL_DENY_TAG)
    ) {
        Text(stringResource(R.string.approval_deny))
    }

    if (state.isSending) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
        ) {
            CircularProgressIndicator(modifier = Modifier.size(24.dp))
            Text(
                text = stringResource(R.string.approval_sending),
                style = MaterialTheme.typography.bodyMedium
            )
        }
    }
}

@Composable
private fun FinalContent(
    message: String,
    onClose: () -> Unit
) {
    Text(
        text = message,
        style = MaterialTheme.typography.bodyLarge,
        modifier = Modifier
            .testTag(APPROVAL_STATUS_TAG)
            // The result is read by the screen reader as soon as it appears
            .semantics { liveRegion = LiveRegionMode.Polite }
    )

    Button(
        onClick = onClose,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = BUTTON_MIN_HEIGHT)
            .testTag(APPROVAL_CLOSE_TAG)
    ) {
        Text(stringResource(R.string.approval_close))
    }
}

@Preview(showBackground = true)
@Composable
private fun ApprovalScreenPendingPreview() {
    StopScrollingTheme {
        ApprovalScreen(
            state = ApprovalUiState.Pending(
                requesterName = "Aurora's phone",
                groupName = "Social Media",
                extensionMinutes = 15,
                remainingSeconds = 24
            ),
            onApprove = {},
            onDeny = {},
            onClose = {}
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun ApprovalScreenExpiredPreview() {
    StopScrollingTheme {
        ApprovalScreen(
            state = ApprovalUiState.Expired,
            onApprove = {},
            onDeny = {},
            onClose = {}
        )
    }
}
