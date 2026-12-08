package com.example.stopscrolling.ui.settings

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.stopscrolling.R
import com.example.stopscrolling.bluetooth.PairedDevice
import com.example.stopscrolling.data.TrustedPartner
import com.example.stopscrolling.permission.PermissionStatus

/*
 * The trusted partner part of the settings (US-26): shows the chosen partner,
 * the paired phones to choose from, and what to do when Bluetooth cannot be used.
 */
@Composable
fun PartnerSection(viewModel: PartnerViewModel) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current

    // The user can pair a phone or turn Bluetooth on in the Android settings,
    // so everything is checked again every time this screen is shown
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.refresh()
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        val permission = viewModel.permissionToRequest()
        val activity = context.findActivity()

        // After a "no", Android shows no rationale only if the user chose "don't ask again"
        val shouldShowRationale = permission != null &&
            activity != null &&
            ActivityCompat.shouldShowRequestPermissionRationale(activity, permission)

        viewModel.onPermissionResult(granted, shouldShowRationale)
    }

    if (uiState.showPermissionExplanation) {
        PartnerPermissionDialog(
            onConfirm = {
                viewModel.dismissPermissionExplanation()
                viewModel.permissionToRequest()?.let { permissionLauncher.launch(it) }
            },
            onDismiss = viewModel::dismissPermissionExplanation
        )
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = stringResource(R.string.partner_title),
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.semantics { heading() }
        )

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = stringResource(R.string.partner_description),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Spacer(modifier = Modifier.height(16.dp))

        if (!uiState.isLoading) {
            CurrentPartner(
                partner = uiState.partner,
                onRemove = viewModel::removePartner
            )

            Spacer(modifier = Modifier.height(16.dp))
        }

        when (uiState.status) {
            PartnerPickerStatus.NOT_SUPPORTED -> PartnerMessage(
                message = R.string.partner_not_supported
            )

            PartnerPickerStatus.PERMISSION_MISSING -> PartnerPermissionNotice(
                status = uiState.permission,
                onAllow = viewModel::requestPermission,
                onOpenAppSettings = { openAppSettings(context) }
            )

            PartnerPickerStatus.BLUETOOTH_OFF -> PartnerMessageWithButton(
                message = R.string.partner_bluetooth_off,
                buttonText = R.string.partner_open_bluetooth_settings,
                isError = true,
                onClick = { openBluetoothSettings(context) }
            )

            // Not an error: the user only has to pair a phone first
            PartnerPickerStatus.NO_PAIRED_DEVICES -> PartnerMessageWithButton(
                message = R.string.partner_no_paired,
                buttonText = R.string.partner_open_bluetooth_settings,
                isError = false,
                onClick = { openBluetoothSettings(context) }
            )

            // Most phones already have other Bluetooth devices paired, so the list is shown
            // at once. The button is always there to pair the partner's phone.
            PartnerPickerStatus.READY -> {
                PairedDevicesList(
                    devices = uiState.pairedDevices,
                    selectedAddress = uiState.partner?.address,
                    onChoose = viewModel::choosePartner
                )

                Spacer(modifier = Modifier.height(8.dp))

                OutlinedButton(onClick = { openBluetoothSettings(context) }) {
                    Text(stringResource(R.string.partner_open_bluetooth_settings))
                }
            }
        }

        if (uiState.hasError) {
            Spacer(modifier = Modifier.height(16.dp))

            PartnerMessage(message = R.string.partner_save_error)
        }
    }
}

/* The saved partner with a button to remove it, or a short text if there is none. */
@Composable
private fun CurrentPartner(
    partner: TrustedPartner?,
    onRemove: () -> Unit
) {
    if (partner == null) {
        Text(
            text = stringResource(R.string.partner_none),
            style = MaterialTheme.typography.bodyMedium
        )
        return
    }

    Text(
        text = stringResource(R.string.partner_current, partner.name),
        style = MaterialTheme.typography.bodyLarge
    )

    Text(
        text = partner.address,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )

    Spacer(modifier = Modifier.height(8.dp))

    OutlinedButton(onClick = onRemove) {
        Text(stringResource(R.string.partner_remove))
    }
}

/* The paired phones. The saved partner is marked and the others have a "Choose" button. */
@Composable
private fun PairedDevicesList(
    devices: List<PairedDevice>,
    selectedAddress: String?,
    onChoose: (PairedDevice) -> Unit
) {
    Text(
        text = stringResource(R.string.partner_list_title),
        style = MaterialTheme.typography.titleMedium,
        modifier = Modifier.semantics { heading() }
    )

    Spacer(modifier = Modifier.height(8.dp))

    devices.forEach { device ->
        // The screen reader says which phone the button is for
        val chooseDescription = stringResource(R.string.partner_choose_description, device.name)

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = device.name,
                    style = MaterialTheme.typography.bodyLarge
                )

                Text(
                    text = device.address,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (device.address == selectedAddress) {
                Text(
                    text = stringResource(R.string.partner_selected),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
            } else {
                OutlinedButton(
                    onClick = { onChoose(device) },
                    modifier = Modifier.semantics {
                        contentDescription = chooseDescription
                    }
                ) {
                    Text(stringResource(R.string.partner_choose))
                }
            }
        }
    }
}

/* Short explanation shown before the system permission question. */
@Composable
private fun PartnerPermissionDialog(
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.partner_permission_dialog_title)) },
        text = { Text(stringResource(R.string.partner_permission_dialog_message)) },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(stringResource(R.string.permission_continue))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.permission_not_now))
            }
        }
    )
}

/*
 * Tells the user that the Bluetooth permission is missing and what to do.
 * It works like the walking permission notice (US-04).
 */
@Composable
private fun PartnerPermissionNotice(
    status: PermissionStatus,
    onAllow: () -> Unit,
    onOpenAppSettings: () -> Unit
) {
    val denied = status == PermissionStatus.DENIED ||
        status == PermissionStatus.DENIED_PERMANENTLY

    val message = if (denied) {
        R.string.partner_permission_denied
    } else {
        R.string.partner_permission_needed
    }

    val buttonText = when (status) {
        PermissionStatus.DENIED -> R.string.permission_try_again
        PermissionStatus.DENIED_PERMANENTLY -> R.string.permission_open_app_settings
        else -> R.string.permission_allow
    }

    // "Don't ask again": the system question cannot be shown, only the app settings can help
    val onClick = if (status == PermissionStatus.DENIED_PERMANENTLY) {
        onOpenAppSettings
    } else {
        onAllow
    }

    PartnerMessageWithButton(
        message = message,
        buttonText = buttonText,
        isError = true,
        onClick = onClick
    )
}

@Composable
private fun PartnerMessageWithButton(
    @StringRes message: Int,
    @StringRes buttonText: Int,
    isError: Boolean,
    onClick: () -> Unit
) {
    PartnerMessage(message = message, isError = isError)

    Spacer(modifier = Modifier.height(8.dp))

    OutlinedButton(onClick = onClick) {
        Text(stringResource(buttonText))
    }
}

/* A message that the screen reader reads as soon as it appears. */
@Composable
private fun PartnerMessage(
    @StringRes message: Int,
    isError: Boolean = true
) {
    Text(
        text = stringResource(message),
        style = MaterialTheme.typography.bodyMedium,
        color = if (isError) {
            MaterialTheme.colorScheme.error
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
        modifier = Modifier.semantics {
            liveRegion = LiveRegionMode.Polite
        }
    )
}

/* Opens the Bluetooth settings of Android, where the user can turn it on and pair a phone. */
private fun openBluetoothSettings(context: Context) {
    try {
        context.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
    } catch (_: ActivityNotFoundException) {
        // No Bluetooth settings on this phone: nothing else to do
    }
}
