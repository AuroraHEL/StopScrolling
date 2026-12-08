package com.example.stopscrolling.ui.editgroup

import android.view.View
import android.widget.ImageView
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.*
import androidx.compose.runtime.*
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
import com.example.stopscrolling.R
import com.example.stopscrolling.data.InstalledApp
import com.example.stopscrolling.data.LimitType
import com.example.stopscrolling.ui.components.AppSearchField
import com.example.stopscrolling.util.AppSearchFilter

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditGroupScreen(
    groupId: Int,
    initialName: String,
    initialPackages: List<String>,
    initialTimeLimit: Int,
    initialLimitType: LimitType,
    availableApps: List<InstalledApp>,
    onBack: () -> Unit,
    onSave: (Int, String, List<String>, Int, LimitType) -> Unit,
    onDelete: (Int) -> Unit = {},
    isSaving: Boolean = false,
    hasSaveError: Boolean = false
) {
    var name by remember(groupId) {
        mutableStateOf(initialName)
    }

    var selectedPackages by remember(groupId) {
        mutableStateOf(initialPackages.toSet())
    }

    // US-07: text typed in the search field and the apps that match it.
    // The checked apps stay in selectedPackages, also when the search hides them.
    var searchQuery by remember(groupId) {
        mutableStateOf("")
    }

    val visibleApps = remember(availableApps, searchQuery) {
        AppSearchFilter.filterByName(availableApps, searchQuery) { it.name }
    }

    var timeLimit by remember(groupId) {
        mutableIntStateOf(initialTimeLimit)
    }

    var limitType by remember(groupId) {
        mutableStateOf(initialLimitType)
    }

    var expanded by remember {
        mutableStateOf(false)
    }

    var showDeleteDialog by remember(groupId) {
        mutableStateOf(false)
    }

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

    // ---------- Delete Confirmation Dialog ----------

    if (showDeleteDialog) {
        AlertDialog(
            onDismissRequest = {
                if (!isSaving) {
                    showDeleteDialog = false
                }
            },
            title = {
                Text(
                    text = "Delete Group?",
                    modifier = Modifier.semantics {
                        heading()
                    }
                )
            },
            text = {
                Text(
                    "Are you sure you want to delete \"$initialName\"? " +
                            "This will remove the group and its associated apps. " +
                            "If an active Hard Limit applies, deletion will be " +
                            "postponed until 00:00 tomorrow."
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteDialog = false
                        onDelete(groupId)
                    },
                    enabled = !isSaving,
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(
                        text = "Delete",
                        color = MaterialTheme.colorScheme.error
                    )
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showDeleteDialog = false
                    },
                    enabled = !isSaving,
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Cancel")
                }
            }
        )
    }

    // ---------- Main Screen ----------

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "Edit Group",
                        modifier = Modifier.semantics {
                            heading()
                        }
                    )
                },
                navigationIcon = {
                    TextButton(
                        onClick = onBack,
                        enabled = !isSaving,
                        modifier = Modifier
                            .widthIn(min = 48.dp)
                            .heightIn(min = 48.dp)
                    ) {
                        Text(stringResource(R.string.back))
                    }
                }
            )
        }
    ) { padding ->

        // PC-03: Use one scrollable layout so that all controls
        // remain reachable on small screens and at large font sizes.
        LazyColumn(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {

            // ---------- Group Name ----------

            item {
                OutlinedTextField(
                    value = name,
                    onValueChange = {
                        name = it
                    },
                    enabled = !isSaving,
                    label = {
                        Text(stringResource(R.string.group_name))
                    },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                )
            }

            // ---------- Daily Time Limit ----------

            item {
                Text(
                    text = stringResource(R.string.daily_time_limit),
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.semantics {
                        heading()
                    }
                )
            }

            item {
                ExposedDropdownMenuBox(
                    expanded = expanded,
                    onExpandedChange = {
                        if (!isSaving) {
                            expanded = it
                        }
                    }
                ) {
                    OutlinedTextField(
                        value = timeOptions.find {
                            it.first == timeLimit
                        }?.second ?: pluralStringResource(
                            R.plurals.minutes_count,
                            timeLimit,
                            timeLimit
                        ),
                        onValueChange = {},
                        readOnly = true,
                        enabled = !isSaving,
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
                            .heightIn(min = 48.dp)
                    )

                    ExposedDropdownMenu(
                        expanded = expanded,
                        onDismissRequest = {
                            expanded = false
                        }
                    ) {
                        timeOptions.forEach { (minutes, label) ->
                            DropdownMenuItem(
                                text = {
                                    Text(label)
                                },
                                onClick = {
                                    timeLimit = minutes
                                    expanded = false
                                },
                                enabled = !isSaving,
                                modifier = Modifier.heightIn(min = 48.dp)
                            )
                        }
                    }
                }
            }

            // ---------- Limit Type ----------

            item {
                Text(
                    text = stringResource(R.string.limit_type),
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.semantics {
                        heading()
                    }
                )
            }

            item {
                // PC-03: Allow chips to wrap instead of clipping
                // when the user increases the system font size.
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    FilterChip(
                        selected = limitType == LimitType.HARD,
                        onClick = {
                            limitType = LimitType.HARD
                        },
                        enabled = !isSaving,
                        modifier = Modifier.heightIn(min = 48.dp),
                        label = {
                            Text(stringResource(R.string.hard_limit))
                        }
                    )

                    FilterChip(
                        selected = limitType == LimitType.SOFT,
                        onClick = {
                            limitType = LimitType.SOFT
                        },
                        enabled = !isSaving,
                        modifier = Modifier.heightIn(min = 48.dp),
                        label = {
                            Text(stringResource(R.string.soft_limit))
                        }
                    )
                }
            }

            // ---------- Select Apps ----------

            item {
                Text(
                    text = stringResource(R.string.select_apps),
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.semantics {
                        heading()
                    }
                )
            }

            // US-07: Search within the accessible scrolling layout.
            item {
                AppSearchField(
                    query = searchQuery,
                    onQueryChange = { searchQuery = it },
                    enabled = !isSaving
                )
            }

            if (searchQuery.isNotBlank() && visibleApps.isEmpty()) {
                item {
                    Text(
                        text = stringResource(R.string.search_no_results),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier
                            .padding(vertical = 16.dp)
                            .semantics {
                                liveRegion = LiveRegionMode.Polite
                            }
                    )
                }
            }

            items(
                items = visibleApps,
                key = { it.packageName }
            ) { app ->

                // PC-03: The entire row acts as one accessible
                // checkbox with the application name and state.
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .toggleable(
                            value = app.packageName in selectedPackages,
                            enabled = !isSaving,
                            role = Role.Checkbox,
                            onValueChange = {
                                selectedPackages =
                                    if (app.packageName in selectedPackages) {
                                        selectedPackages - app.packageName
                                    } else {
                                        selectedPackages + app.packageName
                                    }
                            }
                        )
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {

                    // Decorative icon: the application name already
                    // provides the accessible label.
                    AndroidView(
                        factory = { context ->
                            ImageView(context).apply {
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
                        modifier = Modifier.weight(1f)
                    )

                    Checkbox(
                        checked = app.packageName in selectedPackages,
                        onCheckedChange = null,
                        enabled = !isSaving
                    )
                }
            }

            // ---------- Save Error ----------

            if (hasSaveError) {
                item {
                    Text(
                        text = "Unable to save changes. " +
                                "Please check the group settings.",
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.semantics {
                            liveRegion = LiveRegionMode.Polite
                        }
                    )
                }
            }

            // ---------- Save Button ----------

            item {
                Button(
                    onClick = {
                        onSave(
                            groupId,
                            name.trim(),
                            selectedPackages.toList(),
                            timeLimit,
                            limitType
                        )
                    },
                    enabled = !isSaving &&
                            name.isNotBlank() &&
                            selectedPackages.isNotEmpty(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                ) {
                    Text(
                        text = if (isSaving) {
                            stringResource(R.string.saving)
                        } else {
                            stringResource(R.string.save)
                        },
                        modifier = Modifier.semantics {
                            liveRegion = LiveRegionMode.Polite
                        }
                    )
                }
            }

            // ---------- Delete Group Button ----------

            item {
                OutlinedButton(
                    onClick = {
                        showDeleteDialog = true
                    },
                    enabled = !isSaving,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp),
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = MaterialTheme.colorScheme.error
                    )
                ) {
                    Text("Delete Group")
                }
            }
        }
    }
}