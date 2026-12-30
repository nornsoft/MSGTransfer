package com.example.msgtransfer.sms

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import com.example.msgtransfer.MsgTransferApp
import com.example.msgtransfer.data.api.ReceivedAt
import com.example.msgtransfer.data.queue.EventCode
import com.example.msgtransfer.data.queue.OutboxEntity
import com.example.msgtransfer.data.queue.log
import com.example.msgtransfer.data.settings.Counter
import com.example.msgtransfer.work.SendWorker
import kotlinx.coroutines.launch
import java.util.UUID

/**
 * Receives incoming SMS. The manifest restricts senders of this broadcast to the system
 * (`BROADCAST_SMS`). Nothing about a message is written to logs.
 */
class SmsReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) return
        val app = context.applicationContext as? MsgTransferApp ?: return
        val incoming = readMessages(intent)
        if (incoming.isEmpty()) return
        val receivedAt = System.currentTimeMillis()
        val pending = goAsync()
        app.appScope.launch {
            try {
                val intake = SmsIntake(app)
                for ((sender, text) in incoming) intake.accept(sender, text, receivedAt)
            } catch (e: Exception) {
                // The message is dropped. Its content must not reach logs or crash reports.
            } finally {
                pending.finish()
            }
        }
    }

    /** Joins the parts of a multipart SMS. Returns sender to text pairs. */
    private fun readMessages(intent: Intent): List<Pair<String, String>> {
        val parts = try {
            Telephony.Sms.Intents.getMessagesFromIntent(intent)
        } catch (e: Exception) {
            null
        } ?: return emptyList()
        val bySender = LinkedHashMap<String, StringBuilder>()
        for (part in parts) {
            if (part == null) continue
            val sender = part.displayOriginatingAddress.orEmpty()
            bySender.getOrPut(sender) { StringBuilder() }.append(part.displayMessageBody.orEmpty())
        }
        return bySender.map { (sender, text) -> sender to text.toString() }
    }
}

/** Decides what happens to one incoming SMS: ignore, skip as sensitive, or put into the queue. */
internal class SmsIntake(private val app: MsgTransferApp) {

    suspend fun accept(sender: String, text: String, receivedAt: Long) {
        val settings = app.settings.current()
        if (!settings.active) return
        if (text.isBlank()) return
        val dao = app.outbox

        if (!settings.forwardSensitive && SensitiveClassifier.isSensitive(sender, text)) {
            // Skipped messages are neither stored nor sent: only the counter changes.
            app.settings.increment(Counter.SKIPPED)
            dao.log(EventCode.SKIPPED_SENSITIVE)
            return
        }

        val shownSender = (if (settings.maskSender) SenderMasker.mask(sender) else sender)
            .trim()
            .take(MAX_SENDER_CHARS)
            .ifEmpty { UNKNOWN_SENDER }
        val externalId = UUID.randomUUID().toString()
        val entity = try {
            OutboxEntity(
                externalId = externalId,
                senderEnc = app.cipher.encrypt(shownSender),
                textEnc = app.cipher.encrypt(limitText(text)),
                receivedAt = ReceivedAt.format(receivedAt),
                createdAt = receivedAt,
            )
        } catch (e: Exception) {
            // Without encryption the message is not stored at all.
            app.settings.increment(Counter.DROPPED)
            dao.log(EventCode.STORAGE_ERROR)
            return
        }
        val id = dao.insert(entity)
        if (!app.settings.current().active) {
            // Forwarding was switched off while this message was being stored.
            dao.delete(id)
            return
        }
        dao.log(EventCode.QUEUED, externalId = externalId)
        app.scheduler.schedulePurge(SendWorker.TTL_MS + SendWorker.PURGE_MARGIN_MS, replace = false)
        app.scheduler.kick()
    }

    /** Cuts the text to the server limit without splitting a surrogate pair. */
    private fun limitText(text: String): String {
        if (text.length <= MAX_TEXT_CHARS) return text
        val end = if (Character.isHighSurrogate(text[MAX_TEXT_CHARS - 1])) {
            MAX_TEXT_CHARS - 1
        } else {
            MAX_TEXT_CHARS
        }
        return text.substring(0, end)
    }

    private companion object {
        const val MAX_SENDER_CHARS = 191
        const val MAX_TEXT_CHARS = 20_000
        const val UNKNOWN_SENDER = "unknown"
    }
}
