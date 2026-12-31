package com.example.msgtransfer.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.example.msgtransfer.R
import com.example.msgtransfer.ui.theme.MSGTransferTheme

/** Tells that a newer version exists. The app itself does not download or install it. */
@Composable
internal fun UpdateCard(versionName: String) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = stringResource(R.string.update_available, versionName),
                style = MaterialTheme.typography.titleMedium,
            )
            Text(stringResource(R.string.update_available_hint))
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun UpdateCardPreview() {
    MSGTransferTheme {
        UpdateCard(versionName = "1.0.5")
    }
}
