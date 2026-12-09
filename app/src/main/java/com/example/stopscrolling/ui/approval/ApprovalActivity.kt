package com.example.stopscrolling.ui.approval

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.stopscrolling.StopScrollingApp
import com.example.stopscrolling.ui.theme.StopScrollingTheme

/**
 * Opens when the user taps the notification of a request from a friend (US-24).
 *
 * It is its own screen and not a part of the navigation of the app, so that it works whatever
 * the app was doing, and the user goes back to what they were doing when they close it.
 */
class ApprovalActivity : ComponentActivity() {

    // A new request can arrive while this screen is open (singleTop): onNewIntent changes it
    private var requestId by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        requestId = intent.getStringExtra(EXTRA_REQUEST_ID)

        setContent {
            StopScrollingTheme {
                ApprovalRoute(
                    requestId = requestId,
                    onClose = { finish() }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        requestId = intent.getStringExtra(EXTRA_REQUEST_ID)
    }

    companion object {
        const val EXTRA_REQUEST_ID = "extra_unlock_request_id"

        fun createIntent(context: Context, requestId: String): Intent =
            Intent(context, ApprovalActivity::class.java)
                .putExtra(EXTRA_REQUEST_ID, requestId)
    }
}

@Composable
private fun ApprovalRoute(
    requestId: String?,
    onClose: () -> Unit
) {
    val app = LocalContext.current.applicationContext as StopScrollingApp

    // One ViewModel for each request
    val viewModel: ApprovalViewModel = viewModel(
        key = requestId ?: "no-request",
        factory = ApprovalViewModel.factory(app.incomingUnlockRequestRepository, requestId)
    )
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    ApprovalScreen(
        state = state,
        onApprove = viewModel::approve,
        onDeny = viewModel::deny,
        onClose = onClose,
        onTick = viewModel::refresh
    )
}
