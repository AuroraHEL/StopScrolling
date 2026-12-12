package com.example.stopscrolling.ui.overlay

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.example.stopscrolling.R
import com.example.stopscrolling.data.LimitKind
import com.example.stopscrolling.ui.theme.StopScrollingTheme

/**
 * Full-screen lock shown when a hard limit is reached (US-14).
 * It has no logic: the caller decides what "go home" does.
 */
@Composable
fun HardLockScreen(
    groupName: String,
    limitMinutes: Int,
    onGoHome: () -> Unit,
    modifier: Modifier = Modifier,
    // US-13: says if the daily or the weekly limit was reached
    limitKind: LimitKind = LimitKind.DAILY
) {
    Surface(
        modifier = modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .systemBarsPadding()
                // PC-03: Keep all content and the Go Home
                // button reachable at large font sizes.
                .verticalScroll(rememberScrollState())
                .padding(
                    horizontal = 24.dp,
                    vertical = 32.dp
                ),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            // Decorative icon: the heading and message
            // already explain why the app is locked.
            Icon(
                imageVector = Icons.Filled.Lock,
                contentDescription = null,
                modifier = Modifier.size(72.dp),
                tint = MaterialTheme.colorScheme.error
            )

            Spacer(Modifier.height(24.dp))

            Text(
                text = stringResource(
                    if (limitKind == LimitKind.WEEKLY) {
                        R.string.overlay_hard_title_weekly
                    } else {
                        R.string.overlay_hard_title
                    }
                ),
                style = MaterialTheme.typography.headlineMedium,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics {
                        heading()
                    }
            )

            Spacer(Modifier.height(12.dp))

            // PC-03: Expose changes to the limit message
            // through a polite accessibility live region.
            Text(
                text = stringResource(
                    if (limitKind == LimitKind.WEEKLY) {
                        R.string.overlay_hard_message_weekly
                    } else {
                        R.string.overlay_hard_message
                    },
                    formatDuration(limitMinutes),
                    groupName
                ),
                style = MaterialTheme.typography.bodyLarge,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics {
                        liveRegion = LiveRegionMode.Polite
                    }
            )

            Spacer(Modifier.height(32.dp))

            Button(
                onClick = onGoHome,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
            ) {
                Text(
                    text = stringResource(R.string.overlay_go_home),
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

// ---------- Previews ----------

@Preview(showBackground = true)
@Composable
private fun HardLockScreenPreview() {
    StopScrollingTheme {
        HardLockScreen(
            groupName = "Social Media",
            limitMinutes = 90,
            onGoHome = {}
        )
    }
}

// PC-03: Preview the weekly hard-limit state.
@Preview(
    name = "Weekly Hard Limit",
    showBackground = true
)
@Composable
private fun HardLockScreenWeeklyPreview() {
    StopScrollingTheme {
        HardLockScreen(
            groupName = "Social Media",
            limitMinutes = 600,
            onGoHome = {},
            limitKind = LimitKind.WEEKLY
        )
    }
}

// PC-03: Inspect layout at 200% font scaling.
@Preview(
    name = "Large Font - 200%",
    showBackground = true,
    fontScale = 2.0f,
    widthDp = 320,
    heightDp = 640
)
@Composable
private fun HardLockScreenLargeFontPreview() {
    StopScrollingTheme {
        HardLockScreen(
            groupName = "Social Media and Entertainment",
            limitMinutes = 90,
            onGoHome = {}
        )
    }
}
