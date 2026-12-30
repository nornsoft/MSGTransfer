package com.example.msgtransfer.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.example.msgtransfer.R
import com.example.msgtransfer.data.settings.AppSettings
import com.example.msgtransfer.ui.theme.MSGTransferTheme

/**
 * Privacy switches and app updates. Every privacy change is confirmed by the owner before it is
 * applied.
 */
@Composable
fun SettingsScreen(
    settings: AppSettings,
    versionName: String,
    update: UpdateState,
    onForwardSensitiveChange: (Boolean) -> Unit,
    onMaskSenderChange: (Boolean) -> Unit,
    onCheckUpdate: () -> Unit,
    onDownloadUpdate: () -> Unit,
    onInstallUpdate: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    ScreenColumn(modifier, padding = 16.dp, spacing = 8.dp) {
        TextButton(onClick = onBack) { Text(stringResource(R.string.action_back)) }
        Text(
            text = stringResource(R.string.settings_title),
            style = MaterialTheme.typography.headlineSmall,
        )
        Text(
            text = stringResource(R.string.settings_note),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        SwitchRow(
            title = stringResource(R.string.settings_forward_sensitive_title),
            text = stringResource(R.string.settings_forward_sensitive_text),
            checked = settings.forwardSensitive,
            onCheckedChange = onForwardSensitiveChange,
        )
        SwitchRow(
            title = stringResource(R.string.settings_mask_sender_title),
            text = stringResource(R.string.settings_mask_sender_text),
            checked = settings.maskSender,
            onCheckedChange = onMaskSenderChange,
        )
        Text(
            text = stringResource(R.string.update_installed_version, versionName),
            style = MaterialTheme.typography.titleMedium,
        )
        if (update.hasUpdate) {
            UpdateCard(update, onDownload = onDownloadUpdate, onInstall = onInstallUpdate)
        } else {
            when (update) {
                UpdateState.UpToDate -> Text(stringResource(R.string.update_up_to_date))
                UpdateState.CheckFailed -> Text(
                    text = stringResource(R.string.update_check_failed),
                    color = MaterialTheme.colorScheme.error,
                )

                else -> Unit
            }
            OutlinedButton(onClick = onCheckUpdate, enabled = update != UpdateState.Checking) {
                Text(
                    stringResource(
                        if (update == UpdateState.Checking) {
                            R.string.update_checking
                        } else {
                            R.string.update_action_check
                        }
                    )
                )
            }
        }
    }
}

@Composable
private fun SwitchRow(
    title: String,
    text: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(value = checked, role = Role.Switch, onValueChange = onCheckedChange)
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(
                text = text,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.width(12.dp))
        Switch(checked = checked, onCheckedChange = null)
    }
}

@Preview(showBackground = true)
@Composable
private fun SettingsScreenPreview() {
    MSGTransferTheme {
        SettingsScreen(
            settings = AppSettings(maskSender = true),
            versionName = "1.0",
            update = UpdateState.UpToDate,
            onForwardSensitiveChange = {},
            onMaskSenderChange = {},
            onCheckUpdate = {},
            onDownloadUpdate = {},
            onInstallUpdate = {},
            onBack = {},
        )
    }
}
