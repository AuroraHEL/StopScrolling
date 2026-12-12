package com.example.stopscrolling.ui.mathquiz

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.stopscrolling.R
import com.example.stopscrolling.ui.overlay.EXTENSION_MINUTES
import com.example.stopscrolling.ui.theme.StopScrollingTheme

/**
 * Overlay-safe math quiz card shown when requesting
 * a soft limit extension (US-19).
 *
 * Renders inside the existing Compose host without
 * opening a separate Dialog window.
 */
@Composable
fun MathQuizDialog(
    onDismiss: () -> Unit,
    onQuizSolved: () -> Unit,
    modifier: Modifier = Modifier,
    extensionMinutes: Int = EXTENSION_MINUTES,
    viewModel: MathQuizViewModel = viewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    val focusRequester = remember {
        FocusRequester()
    }

    LaunchedEffect(Unit) {
        focusRequester.requestFocus()
    }

    LaunchedEffect(state.isSolved) {
        if (state.isSolved) {
            viewModel.resetQuiz()
            onQuizSolved()
        }
    }

    // PC-03: Provide a specific accessible error message
    // instead of relying only on the TextField error color.
    val errorMessage = when (state.error) {
        MathQuizError.INVALID_NUMBER ->
            stringResource(R.string.math_quiz_empty_error)

        MathQuizError.WRONG_ANSWER ->
            stringResource(R.string.math_quiz_wrong_error)

        MathQuizError.NONE -> null
    }

    val fontScale = LocalDensity.current.fontScale

    Surface(
        modifier = modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .systemBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(
                    if (fontScale >= 1.5f) 12.dp else 24.dp
                ),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Card(
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(
                            if (fontScale >= 1.5f) {
                                16.dp
                            } else {
                                24.dp
                            }
                        ),
                    horizontalAlignment =
                        Alignment.CenterHorizontally
                ) {
                    Text(
                        text = stringResource(
                            R.string.math_quiz_title,
                            extensionMinutes
                        ),
                        style =
                            MaterialTheme.typography.headlineSmall,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .semantics {
                                heading()
                            }
                    )

                    Spacer(
                        modifier = Modifier.height(12.dp)
                    )

                    Text(
                        text = stringResource(
                            R.string.math_quiz_subtitle,
                            extensionMinutes
                        ),
                        style =
                            MaterialTheme.typography.bodyMedium,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Spacer(
                        modifier = Modifier.height(20.dp)
                    )

                    // PC-03: Make the math expression
                    // easier to locate using heading navigation.
                    Text(
                        text = state.problem.expression,
                        style =
                            MaterialTheme.typography.headlineMedium,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .semantics {
                                heading()
                            }
                    )

                    Spacer(
                        modifier = Modifier.height(16.dp)
                    )

                    OutlinedTextField(
                        value = state.userAnswerInput,
                        onValueChange = viewModel::onAnswerChange,
                        label = {
                            Text(
                                stringResource(
                                    R.string.your_answer
                                )
                            )
                        },
                        singleLine = true,
                        isError = errorMessage != null,
                        supportingText = {
                            if (errorMessage != null) {
                                // PC-03: Expose validation
                                // changes to screen readers.
                                Text(
                                    text = errorMessage,
                                    modifier = Modifier.semantics {
                                        liveRegion =
                                            LiveRegionMode.Polite
                                    }
                                )
                            }
                        },
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Number,
                            imeAction = ImeAction.Done
                        ),
                        keyboardActions = KeyboardActions(
                            onDone = {
                                viewModel.onSubmitAnswer()
                            }
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .focusRequester(focusRequester)
                            .semantics {
                                if (errorMessage != null) {
                                    error(errorMessage)
                                }
                            }
                    )

                    Spacer(
                        modifier = Modifier.height(20.dp)
                    )

                    MathQuizActions(
                        onCancel = {
                            viewModel.resetQuiz()
                            onDismiss()
                        },
                        onSubmit = {
                            viewModel.onSubmitAnswer()
                        }
                    )
                }
            }
        }
    }
}

/**
 * PC-03: Adapt the action buttons to narrow screens
 * and large accessibility font sizes.
 */
@Composable
private fun MathQuizActions(
    onCancel: () -> Unit,
    onSubmit: () -> Unit
) {
    BoxWithConstraints(
        modifier = Modifier.fillMaxWidth()
    ) {
        val fontScale = LocalDensity.current.fontScale

        val useVerticalLayout =
            maxWidth < 240.dp || fontScale >= 1.5f

        if (useVerticalLayout) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement =
                    Arrangement.spacedBy(8.dp)
            ) {
                TextButton(
                    onClick = onCancel,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                ) {
                    Text(
                        text = stringResource(R.string.cancel),
                        textAlign = TextAlign.Center
                    )
                }

                Button(
                    onClick = onSubmit,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                ) {
                    Text(
                        text = stringResource(R.string.submit),
                        textAlign = TextAlign.Center
                    )
                }
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement =
                    Arrangement.spacedBy(
                        8.dp,
                        Alignment.End
                    ),
                verticalAlignment =
                    Alignment.CenterVertically
            ) {
                TextButton(
                    onClick = onCancel,
                    modifier = Modifier
                        .widthIn(min = 48.dp)
                        .heightIn(min = 48.dp)
                ) {
                    Text(
                        text = stringResource(R.string.cancel),
                        textAlign = TextAlign.Center
                    )
                }

                Button(
                    onClick = onSubmit,
                    modifier = Modifier
                        .widthIn(min = 48.dp)
                        .heightIn(min = 48.dp)
                ) {
                    Text(
                        text = stringResource(R.string.submit),
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }
}

// ---------- Previews ----------

@Preview(showBackground = true)
@Composable
private fun MathQuizDialogPreview() {
    StopScrollingTheme {
        MathQuizDialog(
            onDismiss = {},
            onQuizSolved = {},
            viewModel = remember {
                MathQuizViewModel()
            }
        )
    }
}

// PC-03: Inspect the quiz at 200% font scaling.
@Preview(
    name = "Math Quiz - Large Font 200%",
    showBackground = true,
    fontScale = 2.0f,
    widthDp = 320,
    heightDp = 640
)
@Composable
private fun MathQuizDialogLargeFontPreview() {
    StopScrollingTheme {
        MathQuizDialog(
            onDismiss = {},
            onQuizSolved = {},
            viewModel = remember {
                MathQuizViewModel()
            }
        )
    }
}
