package com.example.msgtransfer.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.example.msgtransfer.R
import com.example.msgtransfer.data.queue.DeliveryEventEntity
import com.example.msgtransfer.data.queue.EventCode
import com.example.msgtransfer.data.settings.AppSettings
import com.example.msgtransfer.data.settings.Notice
import com.example.msgtransfer.ui.theme.MSGTransferTheme
import java.text.DateFormat
import java.util.Date

/** Forwarding status, counters and the delivery log. Message content is never shown. */
@Composable
fun MainScreen(
    settings: AppSettings,
    queueSize: Int,
    events: List<DeliveryEventEntity>,
    smsGranted: Boolean,
    batteryExempt: Boolean,
    actionFailed: Boolean,
    update: UpdateState,
    onDownloadUpdate: () -> Unit,
    onInstallUpdate: () -> Unit,
    onForwardingChange: (Boolean) -> Unit,
    onGrantSms: () -> Unit,
    onRequestBatteryExemption: () -> Unit,
    onOpenSettings: () -> Unit,
    onUnbind: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val timeFormat = remember {
        DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.MEDIUM)
    }
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .toggleable(
                            value = settings.forwardingEnabled,
                            role = Role.Switch,
                            onValueChange = onForwardingChange,
                        )
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.main_forwarding_title),
                            style = MaterialTheme.typography.titleLarge,
                        )
                        Text(
                            text = stringResource(
                                if (settings.forwardingEnabled) {
                                    R.string.main_forwarding_on
                                } else {
                                    R.string.main_forwarding_off
                                }
                            ),
                            style = MaterialTheme.typography.bodyLarge,
                        )
                    }
                    Switch(checked = settings.forwardingEnabled, onCheckedChange = null)
                }
            }
        }
        if (update.hasUpdate) {
            item {
                UpdateCard(update, onDownload = onDownloadUpdate, onInstall = onInstallUpdate)
            }
        }
        if (actionFailed) {
            item { WarningCard(text = stringResource(R.string.error_action_failed)) }
        }
        if (settings.notice == Notice.STOPPED_IN_BOT) {
            item { WarningCard(text = stringResource(R.string.main_notice_stopped_in_bot)) }
        }
        if (settings.forwardingEnabled && !smsGranted) {
            item {
                WarningCard(
                    text = stringResource(R.string.main_warning_sms_permission),
                    actionLabel = stringResource(R.string.main_action_grant_sms),
                    onAction = onGrantSms,
                )
            }
        }
        if (settings.forwardingEnabled && !batteryExempt) {
            item {
                WarningCard(
                    text = stringResource(R.string.main_warning_battery),
                    actionLabel = stringResource(R.string.main_action_battery),
                    onAction = onRequestBatteryExemption,
                )
            }
        }
        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = stringResource(R.string.main_counters_title),
                        style = MaterialTheme.typography.titleMedium,
                    )
                    CounterRow(R.string.main_counter_sent, settings.sent.toString())
                    CounterRow(R.string.main_counter_filtered, settings.filtered.toString())
                    CounterRow(R.string.main_counter_skipped, settings.skipped.toString())
                    CounterRow(R.string.main_counter_dropped, settings.dropped.toString())
                    CounterRow(R.string.main_counter_queue, queueSize.toString())
                    CounterRow(
                        R.string.main_counter_last_sent,
                        if (settings.lastSentAt > 0) {
                            timeFormat.format(Date(settings.lastSentAt))
                        } else {
                            stringResource(R.string.main_counter_never)
                        },
                    )
                }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedButton(onClick = onOpenSettings) {
                    Text(stringResource(R.string.main_action_settings))
                }
                TextButton(onClick = onUnbind) {
                    Text(stringResource(R.string.main_action_unbind))
                }
            }
        }
        item {
            Text(
                text = stringResource(R.string.main_log_title),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
        if (events.isEmpty()) {
            item {
                Text(
                    text = stringResource(R.string.main_log_empty),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        items(events, key = { it.id }) { event ->
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(eventLabel(event.code), style = MaterialTheme.typography.bodyLarge)
                Text(
                    text = eventDetails(event, timeFormat.format(Date(event.at))),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun CounterRow(@StringRes label: Int, value: String) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(stringResource(label), modifier = Modifier.weight(1f))
        Text(value)
    }
}

@Composable
private fun eventDetails(event: DeliveryEventEntity, time: String): String {
    val parts = mutableListOf(time)
    event.httpStatus?.let { parts += stringResource(R.string.main_log_http, it) }
    event.externalId?.let { parts += stringResource(R.string.main_log_id, it.take(8)) }
    return parts.joinToString(" · ")
}

@Composable
private fun eventLabel(code: String): String = stringResource(
    when (EventCode.entries.firstOrNull { it.name == code }) {
        EventCode.SENT -> R.string.event_sent
        EventCode.FILTERED -> R.string.event_filtered
        EventCode.DUPLICATE -> R.string.event_duplicate
        EventCode.QUEUED -> R.string.event_queued
        EventCode.SKIPPED_SENSITIVE -> R.string.event_skipped_sensitive
        EventCode.RETRY -> R.string.event_retry
        EventCode.IN_PROGRESS -> R.string.event_in_progress
        EventCode.RATE_LIMITED -> R.string.event_rate_limited
        EventCode.REJECTED -> R.string.event_rejected
        EventCode.EXPIRED -> R.string.event_expired
        EventCode.DECRYPT_FAILED -> R.string.event_decrypt_failed
        EventCode.STORAGE_ERROR -> R.string.event_storage_error
        EventCode.TOKEN_RESET -> R.string.event_token_reset
        EventCode.FORWARDING_STOPPED -> R.string.event_forwarding_stopped
        EventCode.BOUND -> R.string.event_bound
        EventCode.UNBOUND -> R.string.event_unbound
        EventCode.FORWARDING_ON -> R.string.event_forwarding_on
        EventCode.FORWARDING_OFF -> R.string.event_forwarding_off
        EventCode.WORKER_ERROR -> R.string.event_worker_error
        null -> R.string.event_unknown
    }
)

@Preview(showBackground = true)
@Composable
private fun MainScreenPreview() {
    MSGTransferTheme {
        MainScreen(
            settings = AppSettings(
                consentGiven = true,
                bound = true,
                forwardingEnabled = true,
                sent = 12,
                skipped = 3,
            ),
            queueSize = 1,
            events = listOf(
                DeliveryEventEntity(
                    id = 2,
                    at = 0,
                    code = EventCode.SENT.name,
                    httpStatus = 200,
                    externalId = "1a2b3c4d-0000",
                ),
                DeliveryEventEntity(id = 1, at = 0, code = EventCode.SKIPPED_SENSITIVE.name),
            ),
            smsGranted = true,
            batteryExempt = false,
            actionFailed = false,
            update = UpdateState.Idle,
            onDownloadUpdate = {},
            onInstallUpdate = {},
            onForwardingChange = {},
            onGrantSms = {},
            onRequestBatteryExemption = {},
            onOpenSettings = {},
            onUnbind = {},
        )
    }
}
