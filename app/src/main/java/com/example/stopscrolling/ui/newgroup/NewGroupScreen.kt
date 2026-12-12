package com.example.stopscrolling.ui.newgroup

import android.view.View
import android.widget.ImageView
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.stopscrolling.R
import com.example.stopscrolling.data.InstalledApp
import com.example.stopscrolling.data.LimitType
import com.example.stopscrolling.ui.components.AppSearchField

@OptIn(
    ExperimentalMaterial3Api::class,
    ExperimentalLayoutApi::class
)
@Composable
fun NewGroupScreen(
    viewModel: NewGroupViewModel,
    onBack: () -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(state.saved) {
        if (state.saved) onBack()
    }

    // US-12/17: Time limit options
    var expanded by remember { mutableStateOf(false) }

    val timeOptions = listOf(
        0 to stringResource(R.string.no_limit),
        1 to pluralStringResource(R.plurals.minutes_count, 1, 1),
        2 to pluralStringResource(R.plurals.minutes_count, 2, 2),
        3 to pluralStringResource(R.plurals.minutes_count, 3, 3),
        5 to pluralStringResource(R.plurals.minutes_count, 5, 5),
        10 to pluralStringResource(R.plurals.minutes_count, 10, 10),
        15 to pluralStringResource(R.plurals.minutes_count, 15, 15),
        30 to pluralStringResource(R.plurals.minutes_count, 30, 30),
        45 to pluralStringResource(R.plurals.minutes_count, 45, 45),
        60 to stringResource(R.string.one_hour),
        90 to stringResource(R.string.one_hour_thirty_minutes),
        120 to stringResource(R.string.two_hours),
        180 to stringResource(R.string.three_hours),
        240 to stringResource(R.string.four_hours),
        300 to stringResource(R.string.five_hours),
        360 to stringResource(R.string.six_hours),
        480 to stringResource(R.string.eight_hours),
        600 to stringResource(R.string.ten_hours)
    )

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.new_group),
                        modifier = Modifier.semantics {
                            heading()
                        }
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.back)
                        )
                    }
                }
            )
        },
        bottomBar = {
            Button(
                onClick = viewModel::onSaveClick,
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(16.dp)
                    .heightIn(min = 48.dp)
            ) {
                Text(stringResource(R.string.save))
            }
        }
    ) { padding ->

        // PC-03: Make the entire form scrollable to support
        // small screens and larger accessibility font sizes.
        LazyColumn(
            modifier = Modifier
                .padding(padding)
                .padding(horizontal = 16.dp)
                .fillMaxSize()
        ) {

            // Group Name
            item {
                OutlinedTextField(
                    value = state.name,
                    onValueChange = viewModel::onNameChange,
                    label = {
                        Text(stringResource(R.string.group_name))
                    },
                    singleLine = true,
                    isError = state.nameError,
                    supportingText = {
                        if (state.nameError) {
                            Text(
                                text = stringResource(
                                    R.string.group_name_error
                                ),
                                modifier = Modifier.semantics {
                                    liveRegion = LiveRegionMode.Polite
                                }
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(Modifier.height(16.dp))
            }

            // US-12/17: Daily Time Limit Picker
            item {
                Text(
                    text = stringResource(R.string.daily_time_limit),
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.semantics {
                        heading()
                    }
                )

                Spacer(Modifier.height(8.dp))

                ExposedDropdownMenuBox(
                    expanded = expanded,
                    onExpandedChange = { expanded = it }
                ) {
                    OutlinedTextField(
                        value = timeOptions.find {
                            it.first == state.timeLimit
                        }?.second ?: pluralStringResource(
                            R.plurals.minutes_count,
                            state.timeLimit,
                            state.timeLimit
                        ),
                        onValueChange = {},
                        readOnly = true,
                        label = {
                            Text(stringResource(R.string.time_limit))
                        },
                        trailingIcon = {
                            ExposedDropdownMenuDefaults.TrailingIcon(
                                expanded = expanded
                            )
                        },
                        modifier = Modifier
                            .menuAnchor(
                                ExposedDropdownMenuAnchorType.PrimaryNotEditable
                            )
                            .fillMaxWidth()
                    )

                    ExposedDropdownMenu(
                        expanded = expanded,
                        onDismissRequest = {
                            expanded = false
                        }
                    ) {
                        timeOptions.forEach { (minutes, label) ->
                            DropdownMenuItem(
                                text = { Text(label) },
                                onClick = {
                                    viewModel.onTimeLimitChange(minutes)
                                    expanded = false
                                },
                                modifier = Modifier.heightIn(min = 48.dp)
                            )
                        }
                    }
                }

                Spacer(Modifier.height(16.dp))
            }

            // US-12/17: Hard / Soft Limit
            item {
                Text(
                    text = stringResource(R.string.limit_type),
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.semantics {
                        heading()
                    }
                )

                Spacer(Modifier.height(8.dp))

                // PC-03: Allow chips to wrap when text is enlarged.
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    FilterChip(
                        selected = state.limitType == LimitType.HARD,
                        onClick = {
                            viewModel.onLimitTypeChange(LimitType.HARD)
                        },
                        label = {
                            Text(stringResource(R.string.hard_limit))
                        },
                        modifier = Modifier.heightIn(min = 48.dp)
                    )

                    FilterChip(
                        selected = state.limitType == LimitType.SOFT,
                        onClick = {
                            viewModel.onLimitTypeChange(LimitType.SOFT)
                        },
                        label = {
                            Text(stringResource(R.string.soft_limit))
                        },
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                }

                Spacer(Modifier.height(16.dp))
            }

            // US-13: Optional weekly limit
            item {
                WeeklyLimitSection(
                    enabled = state.weeklyEnabled,
                    hoursText = state.weeklyHoursText,
                    minutesText = state.weeklyMinutesText,
                    error = state.weeklyLimitError,
                    onEnabledChange = viewModel::onWeeklyEnabledChange,
                    onHoursChange = viewModel::onWeeklyHoursChange,
                    onMinutesChange = viewModel::onWeeklyMinutesChange
                )

                Spacer(Modifier.height(16.dp))
            }

            // Select Apps
            item {
                Text(
                    text = stringResource(R.string.select_apps),
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.semantics {
                        heading()
                    }
                )

                if (state.appsError) {
                    Text(
                        text = stringResource(R.string.select_apps_error),
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.semantics {
                            liveRegion = LiveRegionMode.Polite
                        }
                    )
                }

                Spacer(Modifier.height(8.dp))
            }

            item {
                AppSearchField(
                    query = state.searchQuery,
                    onQueryChange = viewModel::onSearchQueryChange,
                    enabled = !state.isLoading
                )
            }

            if (state.isLoading) {
                item {
                    Box(
                        modifier = Modifier.fillMaxWidth().padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator()
                    }
                }
            } else if (state.searchQuery.isNotBlank() && state.visibleApps.isEmpty()) {
                item {
                    Text(
                        text = stringResource(R.string.search_no_results),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(vertical = 16.dp)
                            .semantics { liveRegion = LiveRegionMode.Polite }
                    )
                }
            } else {
                items(items = state.visibleApps, key = { it.packageName }) { app ->
                    AppCheckRow(
                        app = app,
                        checked = app.packageName in state.selectedPackages,
                        onToggle = { viewModel.onAppToggle(app.packageName) }
                    )
                }
            }

            item {
                Spacer(Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun AppCheckRow(
    app: InstalledApp,
    checked: Boolean,
    onToggle: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .toggleable(
                value = checked,
                role = Role.Checkbox,
                onValueChange = { onToggle() }
            )
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        AndroidView(
            factory = { context ->
                ImageView(context).apply {
                    // PC-03: The app name already identifies this row.
                    // Exclude the decorative icon from accessibility.
                    importantForAccessibility =
                        View.IMPORTANT_FOR_ACCESSIBILITY_NO
                    contentDescription = null
                }
            },
            update = { imageView ->
                imageView.setImageDrawable(app.icon)
            },
            modifier = Modifier.size(40.dp)
        )

        Spacer(Modifier.width(16.dp))

        Text(
            text = app.name,
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.weight(1f)
        )

        Checkbox(
            checked = checked,
            onCheckedChange = null
        )
    }
}