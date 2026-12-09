package com.example.stopscrolling.ui.newgroup

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.stopscrolling.R
import com.example.stopscrolling.util.WeeklyLimitError

/*
 * US-13: optional weekly limit of a group, in hours and minutes.
 * This composable has no logic and no state: the ViewModel keeps
 * the values and the error.
 * The group edit screen (US-09) can reuse it as it is.
 */
@Composable
fun WeeklyLimitSection(
    enabled: Boolean,
    hoursText: String,
    minutesText: String,
    error: WeeklyLimitError?,
    onEnabledChange: (Boolean) -> Unit,
    onHoursChange: (String) -> Unit,
    onMinutesChange: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxWidth()
    ) {
        // The whole row is the switch, so that TalkBack
        // reads the label together with the switch state.
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .toggleable(
                    value = enabled,
                    role = Role.Switch,
                    onValueChange = onEnabledChange
                )
                .semantics {
                    heading()
                }
                .padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = stringResource(R.string.weekly_time_limit),
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.weight(1f)
            )

            Switch(
                checked = enabled,
                onCheckedChange = null
            )
        }

        if (enabled) {
            Spacer(Modifier.height(8.dp))

            // PC-03: Stack input fields vertically on narrow
            // screens or when accessibility font scaling is large.
            BoxWithConstraints(
                modifier = Modifier.fillMaxWidth()
            ) {
                val fontScale = LocalDensity.current.fontScale

                val useVerticalLayout =
                    maxWidth < 320.dp || fontScale >= 1.5f

                if (useVerticalLayout) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        WeeklyLimitInput(
                            value = hoursText,
                            onValueChange = onHoursChange,
                            label = stringResource(R.string.weekly_hours),
                            isError = error != null,
                            imeAction = ImeAction.Next,
                            modifier = Modifier.fillMaxWidth()
                        )

                        WeeklyLimitInput(
                            value = minutesText,
                            onValueChange = onMinutesChange,
                            label = stringResource(R.string.weekly_minutes),
                            isError = error != null,
                            imeAction = ImeAction.Done,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        WeeklyLimitInput(
                            value = hoursText,
                            onValueChange = onHoursChange,
                            label = stringResource(R.string.weekly_hours),
                            isError = error != null,
                            imeAction = ImeAction.Next,
                            modifier = Modifier.weight(1f)
                        )

                        WeeklyLimitInput(
                            value = minutesText,
                            onValueChange = onMinutesChange,
                            label = stringResource(R.string.weekly_minutes),
                            isError = error != null,
                            imeAction = ImeAction.Done,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            Spacer(Modifier.height(4.dp))

            if (error != null) {
                // PC-03: Announce validation errors to screen readers.
                Text(
                    text = stringResource(errorMessage(error)),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.semantics {
                        liveRegion = LiveRegionMode.Polite
                    }
                )
            } else {
                Text(
                    text = stringResource(R.string.weekly_limit_hint),
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
    }
}

/**
 * Shared numeric input for weekly limit hours and minutes.
 */
@Composable
private fun WeeklyLimitInput(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    isError: Boolean,
    imeAction: ImeAction,
    modifier: Modifier = Modifier
) {
    OutlinedTextField(
        value = value,
        // Digits only, 3 digits at most.
        onValueChange = {
            onValueChange(it.filter(Char::isDigit).take(3))
        },
        label = {
            Text(label)
        },
        singleLine = true,
        isError = isError,
        keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.Number,
            imeAction = imeAction
        ),
        modifier = modifier.heightIn(min = 48.dp)
    )
}

private fun errorMessage(error: WeeklyLimitError): Int =
    when (error) {
        WeeklyLimitError.EMPTY ->
            R.string.weekly_limit_error_empty

        WeeklyLimitError.NOT_POSITIVE ->
            R.string.weekly_limit_error_not_positive

        WeeklyLimitError.TOO_LONG ->
            R.string.weekly_limit_error_too_long

        WeeklyLimitError.BELOW_DAILY ->
            R.string.weekly_limit_error_below_daily
    }
