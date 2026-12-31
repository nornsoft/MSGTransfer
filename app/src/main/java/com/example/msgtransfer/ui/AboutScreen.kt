package com.example.msgtransfer.ui

import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.example.msgtransfer.R
import com.example.msgtransfer.ui.theme.MSGTransferTheme

private const val SOURCE_URL = "https://github.com/nornsoft/MSGTransfer"

/** App version, source code address and license. The license text must match /LICENSE. */
@Composable
fun AboutScreen(
    versionName: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    ScreenColumn(modifier, padding = 16.dp, spacing = 8.dp) {
        TextButton(onClick = onBack) { Text(stringResource(R.string.action_back)) }
        Text(
            text = stringResource(R.string.about_title),
            style = MaterialTheme.typography.headlineSmall,
        )
        Text(
            text = stringResource(R.string.app_name),
            style = MaterialTheme.typography.titleMedium,
        )
        Text(stringResource(R.string.update_installed_version, versionName))
        Text(
            text = stringResource(R.string.about_source_title),
            style = MaterialTheme.typography.titleMedium,
        )
        SelectionContainer { Text(SOURCE_URL) }
        Text(
            text = stringResource(R.string.about_license_title),
            style = MaterialTheme.typography.titleMedium,
        )
        Text(stringResource(R.string.about_copyright))
        Text(
            text = stringResource(R.string.about_license_text),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun AboutScreenPreview() {
    MSGTransferTheme {
        AboutScreen(versionName = "1.0", onBack = {})
    }
}
