package com.example.stopscrolling.ui.onboarding

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.stopscrolling.R

/**
 * Welcome tutorial page content (US-01).
 */
private data class TutorialPage(
    val titleRes: Int,
    val descriptionRes: Int,
    val detailRes: Int
)

private val tutorialPages = listOf(
    TutorialPage(
        titleRes = R.string.tutorial_groups_title,
        descriptionRes = R.string.tutorial_groups_description,
        detailRes = R.string.tutorial_groups_detail
    ),
    TutorialPage(
        titleRes = R.string.tutorial_challenges_title,
        descriptionRes = R.string.tutorial_challenges_description,
        detailRes = R.string.tutorial_challenges_detail
    ),
    TutorialPage(
        titleRes = R.string.tutorial_insights_title,
        descriptionRes = R.string.tutorial_insights_description,
        detailRes = R.string.tutorial_insights_detail
    )
)

/**
 * Displays the three-step welcome tutorial.
 *
 * The tutorial is skipped automatically for returning users.
 * Completion and skipping are persisted by the ViewModel.
 */
@Composable
fun WelcomeTutorialScreen(
    viewModel: WelcomeTutorialViewModel,
    onCompleted: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(uiState.isCompleted) {
        if (uiState.isCompleted) {
            onCompleted()
        }
    }

    // Allow Android Back to return to the previous tutorial page.
    BackHandler(
        enabled = uiState.currentPage > 0 &&
                !uiState.isLoading &&
                !uiState.isSaving &&
                !uiState.isCompleted &&
                !uiState.hasError
    ) {
        viewModel.previousPage()
    }

    if (uiState.isLoading || uiState.isCompleted) {
        val loadingDescription =
            stringResource(R.string.tutorial_loading)

        Box(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding(),
            contentAlignment = Alignment.Center
        ) {
            CircularProgressIndicator(
                modifier = Modifier.semantics {
                    contentDescription = loadingDescription
                }
            )
        }

        return
    }

    if (uiState.hasError) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = stringResource(R.string.tutorial_error),
                color = MaterialTheme.colorScheme.error,
                textAlign = TextAlign.Center,
                modifier = Modifier.semantics {
                    liveRegion = LiveRegionMode.Polite
                }
            )

            Spacer(modifier = Modifier.height(16.dp))

            Button(
                onClick = viewModel::loadTutorialStatus
            ) {
                Text(stringResource(R.string.tutorial_retry))
            }
        }

        return
    }

    val page = tutorialPages[uiState.currentPage]

    val isLastPage =
        uiState.currentPage == tutorialPages.lastIndex

    val skipDescription =
        stringResource(R.string.tutorial_skip_description)

    val backDescription =
        stringResource(R.string.tutorial_back_description)

    val nextDescription =
        stringResource(
            if (isLastPage) {
                R.string.tutorial_get_started_description
            } else {
                R.string.tutorial_next_description
            }
        )

    val savingDescription =
        stringResource(R.string.tutorial_saving)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .safeDrawingPadding()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Skip is available on every tutorial page.
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End
        ) {
            TextButton(
                onClick = viewModel::completeTutorial,
                enabled = !uiState.isSaving,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .semantics {
                        contentDescription = skipDescription
                    }
            ) {
                Text(stringResource(R.string.tutorial_skip))
            }
        }

        Spacer(modifier = Modifier.height(24.dp))

        Text(
            text = stringResource(R.string.tutorial_welcome),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.primary,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(32.dp))

        // Current tutorial page.
        Text(
            text = stringResource(page.titleRes),
            style = MaterialTheme.typography.headlineMedium,
            textAlign = TextAlign.Center,
            modifier = Modifier.semantics {
                heading()
                liveRegion = LiveRegionMode.Polite
            }
        )

        Spacer(modifier = Modifier.height(16.dp))

        Text(
            text = stringResource(page.descriptionRes),
            style = MaterialTheme.typography.bodyLarge,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(24.dp))

        OutlinedCard(
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = stringResource(page.detailRes),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(20.dp)
            )
        }

        Spacer(modifier = Modifier.height(32.dp))

        TutorialProgressIndicator(
            currentPage = uiState.currentPage,
            pageCount = tutorialPages.size
        )

        Spacer(modifier = Modifier.height(24.dp))

        // Next on pages 1 and 2, Get Started on page 3.
        Button(
            onClick = {
                if (isLastPage) {
                    viewModel.completeTutorial()
                } else {
                    viewModel.nextPage()
                }
            },
            enabled = !uiState.isSaving,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .semantics {
                    contentDescription =
                        if (uiState.isSaving) {
                            savingDescription
                        } else {
                            nextDescription
                        }
                }
        ) {
            if (uiState.isSaving) {
                CircularProgressIndicator(
                    modifier = Modifier.size(20.dp),
                    strokeWidth = 2.dp,
                    color = MaterialTheme.colorScheme.onPrimary
                )
            } else {
                Text(
                    stringResource(
                        if (isLastPage) {
                            R.string.tutorial_get_started
                        } else {
                            R.string.tutorial_next
                        }
                    )
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Back is disabled on the first page.
        OutlinedButton(
            onClick = viewModel::previousPage,
            enabled = uiState.currentPage > 0 &&
                    !uiState.isSaving,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .semantics {
                    contentDescription = backDescription
                }
        ) {
            Text(stringResource(R.string.back))
        }
    }
}

/**
 * Visual and accessible tutorial progress indicator.
 */
@Composable
private fun TutorialProgressIndicator(
    currentPage: Int,
    pageCount: Int
) {
    val progressDescription = stringResource(
        R.string.tutorial_progress_description,
        currentPage + 1,
        pageCount
    )

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.semantics(mergeDescendants = true) {
            contentDescription = progressDescription
            liveRegion = LiveRegionMode.Polite
        }
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            repeat(pageCount) { index ->
                val isSelected = index == currentPage

                Box(
                    modifier = Modifier
                        .width(
                            if (isSelected) 24.dp else 8.dp
                        )
                        .height(8.dp)
                        .background(
                            color = if (isSelected) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.outlineVariant
                            },
                            shape = CircleShape
                        )
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = stringResource(
                R.string.tutorial_progress,
                currentPage + 1,
                pageCount
            ),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}