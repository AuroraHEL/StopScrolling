package com.example.stopscrolling.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.stopscrolling.R
import com.example.stopscrolling.demo.DemoSeedResult
import com.example.stopscrolling.demo.isDemoDataAvailable
import com.example.stopscrolling.ui.theme.StopScrollingTheme

internal const val DEMO_DATA_LOAD_TAG = "demo_data_load"
internal const val DEMO_DATA_RESULT_TAG = "demo_data_result"

/**
 * Settings section that loads sample data for a live demo (PC-06).
 * It shows nothing in a release build (see [isDemoDataAvailable]).
 */
@Composable
fun DemoDataSection(modifier: Modifier = Modifier) {
    if (!isDemoDataAvailable(LocalContext.current)) return

    val viewModel: DemoDataViewModel = viewModel(factory = DemoDataViewModel.Factory)
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    DemoDataContent(
        state = state,
        onLoad = viewModel::loadDemoData,
        modifier = modifier
    )
}

@Composable
internal fun DemoDataContent(
    state: DemoDataUiState,
    onLoad: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Spacer(modifier = Modifier.height(32.dp))

        Text(
            text = stringResource(R.string.demo_data_title),
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.semantics { heading() }
        )

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = stringResource(R.string.demo_data_description),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Spacer(modifier = Modifier.height(16.dp))

        Button(
            onClick = onLoad,
            enabled = !state.isSeeding,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag(DEMO_DATA_LOAD_TAG)
        ) {
            Text(stringResource(R.string.demo_data_load))
        }

        if (state.isSeeding) {
            Spacer(modifier = Modifier.height(12.dp))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
            ) {
                CircularProgressIndicator(modifier = Modifier.size(24.dp))
                Text(
                    text = stringResource(R.string.demo_data_loading),
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        }

        val result = state.result
        if (result != null && !state.isSeeding) {
            Spacer(modifier = Modifier.height(12.dp))

            // Read by screen readers as soon as it appears
            Column(
                modifier = Modifier
                    .testTag(DEMO_DATA_RESULT_TAG)
                    .semantics { liveRegion = LiveRegionMode.Polite }
            ) {
                Text(
                    text = stringResource(
                        R.string.demo_data_done,
                        result.daysSaved,
                        result.groupsCreated
                    ),
                    style = MaterialTheme.typography.bodyMedium
                )

                if (!result.hasAnyGroup) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = stringResource(R.string.demo_data_no_group_hint),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        }

        if (state.hasError) {
            Spacer(modifier = Modifier.height(12.dp))

            Text(
                text = stringResource(R.string.demo_data_error),
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
            )
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun DemoDataContentPreview() {
    StopScrollingTheme {
        DemoDataContent(
            state = DemoDataUiState(
                result = DemoSeedResult(
                    daysSaved = 34,
                    groupsCreated = 2,
                    groupsAlreadyThere = 0,
                    hasAnyGroup = true
                )
            ),
            onLoad = {}
        )
    }
}
