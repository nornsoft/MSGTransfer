package com.example.msgtransfer.ui

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.example.msgtransfer.R
import com.example.msgtransfer.ui.theme.MSGTransferTheme

/** Explains what leaves the device and asks for explicit consent before anything else. */
@Composable
fun ConsentScreen(onAccept: () -> Unit, modifier: Modifier = Modifier) {
    var checked by rememberSaveable { mutableStateOf(false) }
    ScreenColumn(modifier) {
        Text(
            text = stringResource(R.string.consent_title),
            style = MaterialTheme.typography.headlineSmall,
        )
        Text(stringResource(R.string.consent_what), style = MaterialTheme.typography.bodyLarge)
        Text(stringResource(R.string.consent_excluded), style = MaterialTheme.typography.bodyLarge)
        Text(stringResource(R.string.consent_control), style = MaterialTheme.typography.bodyLarge)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .toggleable(value = checked, role = Role.Checkbox, onValueChange = { checked = it })
                .padding(vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Checkbox(checked = checked, onCheckedChange = null)
            Spacer(Modifier.width(12.dp))
            Text(
                text = stringResource(R.string.consent_checkbox),
                style = MaterialTheme.typography.bodyLarge,
            )
        }
        Button(onClick = onAccept, enabled = checked, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.consent_accept))
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun ConsentScreenPreview() {
    MSGTransferTheme { ConsentScreen(onAccept = {}) }
}
