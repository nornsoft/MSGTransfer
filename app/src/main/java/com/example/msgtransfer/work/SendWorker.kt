package com.example.msgtransfer.work

import android.content.Context
import android.os.SystemClock
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.msgtransfer.MsgTransferApp
import com.example.msgtransfer.data.api.DeliveryKind
import com.example.msgtransfer.data.api.OutgoingMessage
import com.example.msgtransfer.data.api.SendOutcome
import com.example.msgtransfer.data.queue.EventCode
import com.example.msgtransfer.data.queue.OutboxEntity
import com.example.msgtransfer.data.queue.log
import com.example.msgtransfer.data.settings.Counter
import com.example.msgtransfer.data.settings.Notice
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Sends the queue in order, one message at a time, at most 30 requests per minute.
 * Every retry of a message reuses its `external_id`.
 */
class SendWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? MsgTransferApp ?: return Result.success()
        val purgeOnly = inputData.getBoolean(KEY_PURGE_ONLY, false)
        try {
            // Several runs may be scheduled at once; only one touches the queue at a time.
            mutex.withLock {
                if (purgeOnly) purge(app) else drain(app)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            try {
                app.outbox.log(EventCode.WORKER_ERROR)
            } catch (ignored: Exception) {
                // The log itself is unavailable; there is nothing else to record.
            }
            if (purgeOnly) {
                app.scheduler.schedulePurge(ERROR_RETRY_MS, replace = true)
            } else {
                app.scheduler.later(ERROR_RETRY_MS)
            }
        }
        return Result.success()
    }

    private suspend fun purge(app: MsgTransferApp) {
        val dao = app.outbox
        if (!app.settings.current().active) {
            dao.clearOutbox()
            return
        }
        removeExpired(app, System.currentTimeMillis())
        val oldest = dao.oldestCreatedAt() ?: return
        val untilExpiry = (oldest + TTL_MS - System.currentTimeMillis()).coerceIn(0, TTL_MS)
        app.scheduler.kick()
        // Replaces this very run; it is the last thing the run does.
        app.scheduler.schedulePurge(untilExpiry + PURGE_MARGIN_MS, replace = true)
    }

    private suspend fun drain(app: MsgTransferApp) {
        val dao = app.outbox
        val deadline = SystemClock.elapsedRealtime() + RUN_BUDGET_MS
        while (true) {
            if (!app.settings.current().active) {
                dao.clearOutbox()
                return
            }
            val now = System.currentTimeMillis()
            removeExpired(app, now)
            val head = dao.head() ?: return

            val elapsed = SystemClock.elapsedRealtime()
            val wait = maxOf(
                (head.nextAttemptAt - now).coerceAtMost(Backoff.MAX_SERVER_DELAY_MS),
                lastRequestAt + MIN_INTERVAL_MS - elapsed,
            )
            if (wait > 0) {
                if (wait > MAX_INLINE_WAIT_MS || elapsed + wait > deadline) {
                    // Replaces this run if it was started by later(); nothing follows the call.
                    app.scheduler.later(wait)
                    return
                }
                delay(wait)
                continue
            }
            if (elapsed > deadline) {
                app.scheduler.kick()
                return
            }

            val token = app.settings.readToken()
            if (token == null) {
                app.settings.clearBinding(Notice.KEY_LOST)
                dao.clearOutbox()
                dao.log(EventCode.TOKEN_RESET)
                return
            }
            val sender = app.cipher.decrypt(head.senderEnc)
            val text = app.cipher.decrypt(head.textEnc)
            if (sender == null || text == null) {
                drop(app, head, EventCode.DECRYPT_FAILED)
                continue
            }

            lastRequestAt = SystemClock.elapsedRealtime()
            val outcome = withContext(Dispatchers.IO) {
                app.api.send(token, OutgoingMessage(head.externalId, sender, text, head.receivedAt))
            }
            if (!handle(app, head, outcome)) return
        }
    }

    /** Applies the server answer. Returns false when the queue must not be processed further. */
    private suspend fun handle(app: MsgTransferApp, item: OutboxEntity, outcome: SendOutcome): Boolean {
        val dao = app.outbox
        val now = System.currentTimeMillis()
        when (outcome) {
            is SendOutcome.Delivered -> {
                dao.delete(item.id)
                when (outcome.kind) {
                    DeliveryKind.SENT -> app.settings.increment(Counter.SENT, sentAt = now)
                    DeliveryKind.FILTERED -> app.settings.increment(Counter.FILTERED)
                }
                val code = when {
                    outcome.duplicate -> EventCode.DUPLICATE
                    outcome.kind == DeliveryKind.SENT -> EventCode.SENT
                    else -> EventCode.FILTERED
                }
                dao.log(code, 200, item.externalId)
            }

            is SendOutcome.TokenRejected -> {
                app.settings.clearBinding(Notice.TOKEN_RESET)
                dao.clearOutbox()
                dao.log(EventCode.TOKEN_RESET, outcome.httpStatus)
                return false
            }

            is SendOutcome.ForwardingDisabled -> {
                app.settings.setForwardingEnabled(false, Notice.STOPPED_IN_BOT)
                dao.clearOutbox()
                dao.log(EventCode.FORWARDING_STOPPED, outcome.httpStatus)
                return false
            }

            is SendOutcome.InProgress -> {
                dao.scheduleRetry(item.id, item.attempts, now + Backoff.IN_PROGRESS_MS)
                dao.log(EventCode.IN_PROGRESS, outcome.httpStatus, item.externalId)
            }

            is SendOutcome.Rejected -> drop(app, item, EventCode.REJECTED, outcome.httpStatus)

            is SendOutcome.RateLimited -> {
                val pause = Backoff.rateLimitDelay(outcome.retryAfterSeconds)
                dao.scheduleRetry(item.id, item.attempts, now + pause)
                dao.log(EventCode.RATE_LIMITED, outcome.httpStatus, item.externalId)
            }

            is SendOutcome.Retry -> {
                val attempts = item.attempts + 1
                val pause = Backoff.failureDelay(attempts, outcome.retryAfterSeconds)
                dao.scheduleRetry(item.id, attempts, now + pause)
                dao.log(EventCode.RETRY, outcome.httpStatus, item.externalId)
            }
        }
        return true
    }

    /** Removes a message that can never be delivered. */
    private suspend fun drop(
        app: MsgTransferApp,
        item: OutboxEntity,
        code: EventCode,
        httpStatus: Int? = null,
    ) {
        app.outbox.delete(item.id)
        app.settings.increment(Counter.DROPPED)
        app.outbox.log(code, httpStatus, item.externalId)
    }

    private suspend fun removeExpired(app: MsgTransferApp, now: Long) {
        val expired = app.outbox.createdBefore(now - TTL_MS)
        if (expired.isEmpty()) return
        app.outbox.expire(expired, now)
        app.settings.increment(Counter.DROPPED, by = expired.size)
    }

    companion object {
        const val KEY_PURGE_ONLY = "purge_only"

        /** A message that could not be sent within 24 hours is removed. */
        const val TTL_MS = 24L * 60 * 60 * 1000
        const val PURGE_MARGIN_MS = 60_000L

        /** 30 requests per minute; the server allows 35. */
        private const val MIN_INTERVAL_MS = 2_000L

        /** Longer waits are handed back to WorkManager instead of sleeping in the worker. */
        private const val MAX_INLINE_WAIT_MS = 15_000L

        /** WorkManager stops a worker after 10 minutes. */
        private const val RUN_BUDGET_MS = 8L * 60 * 1000
        private const val ERROR_RETRY_MS = 60_000L

        private val mutex = Mutex()

        @Volatile
        private var lastRequestAt = -MIN_INTERVAL_MS
    }
}
