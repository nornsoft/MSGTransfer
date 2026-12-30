package com.example.msgtransfer.work

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequest
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import java.util.concurrent.TimeUnit

/** Schedules [SendWorker]. Runs of the worker are serialised inside the worker itself. */
class SendScheduler(context: Context) {

    private val appContext = context.applicationContext
    private val workManager: WorkManager get() = WorkManager.getInstance(appContext)

    /**
     * Sends the queue as soon as there is a network. A request made while a run is in progress
     * is appended after it, so a message stored at the last moment is not left behind.
     */
    fun kick() {
        workManager.enqueueUniqueWork(
            WORK_NOW,
            ExistingWorkPolicy.APPEND_OR_REPLACE,
            request(delayMillis = 0, purgeOnly = false),
        )
    }

    /** Continues sending after a backoff or a server pause. Only the latest request is kept. */
    fun later(delayMillis: Long) {
        workManager.enqueueUniqueWork(
            WORK_LATER,
            ExistingWorkPolicy.REPLACE,
            request(delayMillis, purgeOnly = false),
        )
    }

    /**
     * Removes messages older than 24 hours even when there is no network.
     * [replace] is used by the purge run itself to schedule the next one.
     */
    fun schedulePurge(delayMillis: Long, replace: Boolean) {
        workManager.enqueueUniqueWork(
            WORK_PURGE,
            if (replace) ExistingWorkPolicy.REPLACE else ExistingWorkPolicy.KEEP,
            request(delayMillis, purgeOnly = true),
        )
    }

    fun cancel() {
        workManager.cancelUniqueWork(WORK_NOW)
        workManager.cancelUniqueWork(WORK_LATER)
        workManager.cancelUniqueWork(WORK_PURGE)
    }

    private fun request(delayMillis: Long, purgeOnly: Boolean): OneTimeWorkRequest {
        val builder = OneTimeWorkRequestBuilder<SendWorker>()
            .setInitialDelay(delayMillis.coerceAtLeast(0), TimeUnit.MILLISECONDS)
            .setInputData(workDataOf(SendWorker.KEY_PURGE_ONLY to purgeOnly))
        if (!purgeOnly) {
            builder.setConstraints(
                Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
            )
        }
        return builder.build()
    }

    private companion object {
        const val WORK_NOW = "send_queue_now"
        const val WORK_LATER = "send_queue_later"
        const val WORK_PURGE = "send_queue_purge"
    }
}
