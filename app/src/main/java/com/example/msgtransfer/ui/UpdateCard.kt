package com.example.msgtransfer.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.example.msgtransfer.R
import com.example.msgtransfer.ui.theme.MSGTransferTheme
import com.example.msgtransfer.update.UpdateManifest

/** True when there is an update to show, as opposed to the result of a check. */
internal val UpdateState.hasUpdate: Boolean
    get() = this is UpdateState.Available ||
        this is UpdateState.Downloading ||
        this is UpdateState.Ready

/** Offers the update. Shows nothing while there is no update. */
@Composable
internal fun UpdateCard(
    state: UpdateState,
    onDownload: () -> Unit,
    onInstall: () -> Unit,
) {
    if (!state.hasUpdate) return
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            when (state) {
                is UpdateState.Available -> {
                    Text(
                        text = stringResource(R.string.update_available, state.manifest.versionName),
                        style = MaterialTheme.typography.titleMedium,
                    )
                    if (state.downloadFailed) {
                        Text(
                            text = stringResource(R.string.update_download_failed),
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                    Button(onClick = onDownload) {
                        Text(stringResource(R.string.update_action_download))
                    }
                }

                is UpdateState.Downloading -> {
                    Text(stringResource(R.string.update_downloading, state.percent))
                    LinearProgressIndicator(
                        progress = { state.percent / 100f },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                is UpdateState.Ready -> {
                    Text(
                        text = stringResource(R.string.update_ready, state.versionName),
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(stringResource(R.string.update_ready_hint))
                    Button(onClick = onInstall) {
                        Text(stringResource(R.string.update_action_install))
                    }
                }

                else -> Unit
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun UpdateCardPreview() {
    MSGTransferTheme {
        UpdateCard(
            state = UpdateState.Available(UpdateManifest(2, "1.0.2", "", 1, "")),
            onDownload = {},
            onInstall = {},
        )
    }
}
