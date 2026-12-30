package com.example.msgtransfer.ui

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.example.msgtransfer.R
import com.example.msgtransfer.data.settings.Notice
import com.example.msgtransfer.ui.theme.MSGTransferTheme

private const val BOT_URL = "https://t.me/Superbupertransferbot"

/** Asks for the 8-digit code issued by the bot. */
@Composable
fun BindScreen(
    state: BindState,
    notice: Notice,
    onCodeChange: (String) -> Unit,
    onBind: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    ScreenColumn(modifier) {
        Text(
            text = stringResource(R.string.bind_title),
            style = MaterialTheme.typography.headlineSmall,
        )
        val noticeText = when (notice) {
            Notice.TOKEN_RESET -> stringResource(R.string.bind_notice_token_reset)
            Notice.KEY_LOST -> stringResource(R.string.bind_notice_key_lost)
            Notice.NONE, Notice.STOPPED_IN_BOT -> null
        }
        if (noticeText != null) WarningCard(noticeText)
        Text(bindStepsText(), style = MaterialTheme.typography.bodyLarge)
        OutlinedButton(
            onClick = { shareBindLink(context) },
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(stringResource(R.string.bind_share_action))
        }
        val errorText = state.error?.let { bindErrorText(it) }
        OutlinedTextField(
            value = state.code,
            onValueChange = onCodeChange,
            label = { Text(stringResource(R.string.bind_code_label)) },
            singleLine = true,
            enabled = !state.inProgress,
            isError = errorText != null,
            supportingText = errorText?.let { text -> { Text(text) } },
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Number,
                imeAction = ImeAction.Done,
            ),
            keyboardActions = KeyboardActions(onDone = { onBind() }),
            modifier = Modifier.fillMaxWidth(),
        )
        Button(onClick = onBind, enabled = !state.inProgress, modifier = Modifier.fillMaxWidth()) {
            if (state.inProgress) {
                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
            } else {
                Text(stringResource(R.string.bind_action))
            }
        }
        Text(
            text = stringResource(R.string.bind_limit_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

private fun shareBindLink(context: Context) {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, context.getString(R.string.bind_share_text, BOT_URL))
    }
    context.startActivity(
        Intent.createChooser(intent, context.getString(R.string.bind_share_action)),
    )
}

@Composable
private fun bindStepsText(): AnnotatedString {
    val steps = stringResource(R.string.bind_steps, BOT_URL)
    val linkColor = MaterialTheme.colorScheme.primary
    val start = steps.indexOf(BOT_URL)
    return buildAnnotatedString {
        if (start < 0) {
            append(steps)
        } else {
            append(steps.substring(0, start))
            withLink(
                LinkAnnotation.Url(
                    url = BOT_URL,
                    styles = TextLinkStyles(
                        style = SpanStyle(color = linkColor, textDecoration = TextDecoration.Underline),
                    ),
                ),
            ) {
                append(BOT_URL)
            }
            append(steps.substring(start + BOT_URL.length))
        }
    }
}

@Composable
private fun bindErrorText(error: BindError): String = when (error) {
    BindError.Format -> stringResource(R.string.bind_error_format)
    BindError.InvalidCode -> stringResource(R.string.bind_error_invalid_code)
    is BindError.RateLimited -> {
        val seconds = error.retryAfterSeconds
        if (seconds != null) {
            stringResource(R.string.bind_error_rate_limited, seconds)
        } else {
            stringResource(R.string.bind_error_rate_limited_unknown)
        }
    }

    BindError.Network -> stringResource(R.string.bind_error_network)
    BindError.Server -> stringResource(R.string.bind_error_server)
    BindError.Client -> stringResource(R.string.bind_error_client)
    BindError.Storage -> stringResource(R.string.bind_error_storage)
}

@Preview(showBackground = true)
@Composable
private fun BindScreenPreview() {
    MSGTransferTheme {
        BindScreen(
            state = BindState(code = "1234", error = BindError.Format),
            notice = Notice.TOKEN_RESET,
            onCodeChange = {},
            onBind = {},
        )
    }
}
