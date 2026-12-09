package com.example.stopscrolling.ui.friendrequest

import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.stopscrolling.R
import com.example.stopscrolling.friendrequest.FriendUnlockError
import com.example.stopscrolling.ui.theme.StopScrollingTheme

internal const val FRIEND_UNLOCK_WAITING_TAG = "friend_unlock_waiting"
internal const val FRIEND_UNLOCK_PROGRESS_TAG = "friend_unlock_progress"
internal const val FRIEND_UNLOCK_APPROVED_TAG = "friend_unlock_approved"
internal const val FRIEND_UNLOCK_DENIED_TAG = "friend_unlock_denied"
internal const val FRIEND_UNLOCK_ERROR_TAG = "friend_unlock_error"
internal const val FRIEND_UNLOCK_RETRY_BUTTON_TAG = "friend_unlock_retry_button"
internal const val FRIEND_UNLOCK_CANCEL_BUTTON_TAG = "friend_unlock_cancel_button"

/**
 * Stateful container binding [FriendUnlockViewModel] to [FriendUnlockScreen] (US-23 / US-25).
 *
 * Automatically starts the request when entering composition, cancels it on dispose or cancel,
 * and invokes [onApproved] at most once per approved request ID.
 */
@Composable
fun FriendUnlockContainer(
    viewModel: FriendUnlockViewModel,
    onCancel: () -> Unit,
    onApproved: () -> Unit,
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val latestOnApproved by rememberUpdatedState(onApproved)

    DisposableEffect(viewModel) {
        viewModel.startRequest()
        onDispose {
            viewModel.cancelRequest()
        }
    }

    LaunchedEffect(state.status) {
        if (state.status is FriendUnlockUiStatus.Approved && viewModel.consumeApprovalIfNeeded()) {
            latestOnApproved()
        }
    }

    FriendUnlockScreen(
        state = state,
        onRetry = viewModel::retryRequest,
        onCancel = {
            viewModel.cancelRequest()
            onCancel()
        },
        modifier = modifier
    )
}

/**
 * Soft-limit friend unlock screen (US-23 / US-25) showing waiting, approved, declined,
 * and recoverable error states with Retry and Cancel actions.
 */
@Composable
fun FriendUnlockScreen(
    state: FriendUnlockUiState,
    onRetry: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier
) {
    // Only register BackHandler when a dispatcher owner exists (WindowManager overlays may not provide one).
    if (LocalOnBackPressedDispatcherOwner.current != null) {
        BackHandler(enabled = true) {
            // Back button cannot bypass the soft-limit overlay (US-14 / US-23).
        }
    }

    Surface(
        modifier = modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = stringResource(R.string.friend_unlock_title),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                modifier = Modifier.semantics { heading() }
            )

            Spacer(Modifier.height(8.dp))

            Text(
                text = stringResource(
                    R.string.friend_unlock_subtitle,
                    state.extensionMinutes,
                    state.groupName,
                    state.partnerName
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )

            Spacer(Modifier.height(24.dp))

            when (val status = state.status) {
                FriendUnlockUiStatus.Idle,
                FriendUnlockUiStatus.Waiting -> {
                    WaitingCard(
                        partnerName = state.partnerName,
                        extensionMinutes = state.extensionMinutes
                    )
                    Spacer(Modifier.height(24.dp))
                    OutlinedButton(
                        onClick = onCancel,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag(FRIEND_UNLOCK_CANCEL_BUTTON_TAG)
                    ) {
                        Text(stringResource(R.string.friend_unlock_cancel))
                    }
                }

                is FriendUnlockUiStatus.Approved -> {
                    ApprovedCard(
                        partnerName = state.partnerName,
                        extensionMinutes = state.extensionMinutes
                    )
                }

                FriendUnlockUiStatus.Denied -> {
                    DeniedCard(
                        partnerName = state.partnerName,
                        onBackToChoices = onCancel
                    )
                }

                is FriendUnlockUiStatus.Error -> {
                    ErrorCard(
                        partnerName = state.partnerName,
                        error = status.error,
                        onRetry = onRetry,
                        onCancel = onCancel
                    )
                }
            }
        }
    }
}

@Composable
private fun WaitingCard(
    partnerName: String,
    extensionMinutes: Int
) {
    val progressDescription = stringResource(
        R.string.friend_unlock_waiting_progress_description,
        partnerName
    )

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag(FRIEND_UNLOCK_WAITING_TAG),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            CircularProgressIndicator(
                modifier = Modifier
                    .testTag(FRIEND_UNLOCK_PROGRESS_TAG)
                    .semantics {
                        contentDescription = progressDescription
                    }
            )

            Spacer(Modifier.height(16.dp))

            Text(
                text = stringResource(R.string.friend_unlock_waiting_title, partnerName),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )

            Spacer(Modifier.height(8.dp))

            Text(
                text = stringResource(R.string.friend_unlock_waiting_message, extensionMinutes),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun ApprovedCard(
    partnerName: String,
    extensionMinutes: Int
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag(FRIEND_UNLOCK_APPROVED_TAG),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.CheckCircle,
                    contentDescription = null,
                    modifier = Modifier.size(28.dp)
                )
                Text(
                    text = stringResource(R.string.friend_unlock_approved_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.semantics {
                        liveRegion = LiveRegionMode.Polite
                    }
                )
            }

            Spacer(Modifier.height(8.dp))

            Text(
                text = stringResource(
                    R.string.friend_unlock_approved_message,
                    partnerName,
                    extensionMinutes
                ),
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun DeniedCard(
    partnerName: String,
    onBackToChoices: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag(FRIEND_UNLOCK_DENIED_TAG),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.errorContainer,
            contentColor = MaterialTheme.colorScheme.onErrorContainer
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = null
                )
                Text(
                    text = stringResource(R.string.friend_unlock_denied_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.semantics {
                        liveRegion = LiveRegionMode.Polite
                    }
                )
            }

            Spacer(Modifier.height(8.dp))

            Text(
                text = stringResource(R.string.friend_unlock_denied_message, partnerName),
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center
            )

            Spacer(Modifier.height(16.dp))

            Button(
                onClick = onBackToChoices,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag(FRIEND_UNLOCK_CANCEL_BUTTON_TAG)
            ) {
                Text(stringResource(R.string.friend_unlock_back_to_choices))
            }
        }
    }
}

@Composable
private fun ErrorCard(
    partnerName: String,
    error: FriendUnlockError,
    onRetry: () -> Unit,
    onCancel: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag(FRIEND_UNLOCK_ERROR_TAG),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.errorContainer,
            contentColor = MaterialTheme.colorScheme.onErrorContainer
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Warning,
                    contentDescription = null
                )
                Text(
                    text = stringResource(R.string.friend_unlock_error_title, partnerName),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.semantics {
                        liveRegion = LiveRegionMode.Polite
                    }
                )
            }

            Spacer(Modifier.height(8.dp))

            Text(
                text = stringResource(error.messageRes()),
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center
            )

            Spacer(Modifier.height(16.dp))

            Button(
                onClick = onRetry,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag(FRIEND_UNLOCK_RETRY_BUTTON_TAG)
            ) {
                Text(stringResource(R.string.friend_unlock_retry))
            }

            Spacer(Modifier.height(8.dp))

            OutlinedButton(
                onClick = onCancel,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag(FRIEND_UNLOCK_CANCEL_BUTTON_TAG)
            ) {
                Text(stringResource(R.string.friend_unlock_cancel))
            }
        }
    }
}

@StringRes
internal fun FriendUnlockError.messageRes(): Int = when (this) {
    FriendUnlockError.TIMEOUT -> R.string.friend_unlock_error_timeout
    FriendUnlockError.PARTNER_OFFLINE -> R.string.friend_unlock_error_partner_offline
    FriendUnlockError.CONNECTION_LOST -> R.string.friend_unlock_error_connection_lost
    FriendUnlockError.BLUETOOTH_OFF -> R.string.friend_unlock_error_bluetooth_off
    FriendUnlockError.PERMISSION_DENIED -> R.string.friend_unlock_error_permission_denied
    FriendUnlockError.INVALID_RESPONSE -> R.string.friend_unlock_error_invalid_response
    FriendUnlockError.UNKNOWN -> R.string.friend_unlock_error_unknown
}

@Preview(showBackground = true)
@Composable
private fun FriendUnlockWaitingPreview() {
    StopScrollingTheme {
        FriendUnlockScreen(
            state = FriendUnlockUiState(
                partnerName = "Adeline's Pixel",
                groupName = "Social Media",
                status = FriendUnlockUiStatus.Waiting
            ),
            onRetry = {},
            onCancel = {}
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun FriendUnlockDeniedPreview() {
    StopScrollingTheme {
        FriendUnlockScreen(
            state = FriendUnlockUiState(
                partnerName = "Adeline's Pixel",
                groupName = "Social Media",
                status = FriendUnlockUiStatus.Denied
            ),
            onRetry = {},
            onCancel = {}
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun FriendUnlockErrorPreview() {
    StopScrollingTheme {
        FriendUnlockScreen(
            state = FriendUnlockUiState(
                partnerName = "Adeline's Pixel",
                groupName = "Social Media",
                status = FriendUnlockUiStatus.Error(FriendUnlockError.TIMEOUT)
            ),
            onRetry = {},
            onCancel = {}
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun FriendUnlockApprovedPreview() {
    StopScrollingTheme {
        FriendUnlockScreen(
            state = FriendUnlockUiState(
                partnerName = "Adeline's Pixel",
                groupName = "Social Media",
                status = FriendUnlockUiStatus.Approved(requestId = "req-1")
            ),
            onRetry = {},
            onCancel = {}
        )
    }
}