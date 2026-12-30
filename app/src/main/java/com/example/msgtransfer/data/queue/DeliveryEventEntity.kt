package com.example.msgtransfer.data.queue

import androidx.room.Entity
import androidx.room.PrimaryKey

/** Everything the delivery log may contain: a code, never message content. */
enum class EventCode {
    SENT,
    FILTERED,
    DUPLICATE,
    QUEUED,
    SKIPPED_SENSITIVE,
    RETRY,
    IN_PROGRESS,
    RATE_LIMITED,
    REJECTED,
    EXPIRED,
    DECRYPT_FAILED,
    STORAGE_ERROR,
    TOKEN_RESET,
    FORWARDING_STOPPED,
    BOUND,
    UNBOUND,
    FORWARDING_ON,
    FORWARDING_OFF,
    WORKER_ERROR,
}

/** A delivery log entry: event code, HTTP status and `external_id` only. */
@Entity(tableName = "delivery_events")
data class DeliveryEventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val at: Long,
    val code: String,
    val httpStatus: Int? = null,
    val externalId: String? = null,
)
