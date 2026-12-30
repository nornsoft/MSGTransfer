package com.example.msgtransfer.data.queue

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * One SMS waiting to be sent. Sender and text are stored encrypted only.
 *
 * [externalId] is created once and reused for every retry, so the server can deduplicate.
 */
@Entity(tableName = "outbox", indices = [Index(value = ["externalId"], unique = true)])
data class OutboxEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val externalId: String,
    val senderEnc: String,
    val textEnc: String,
    /** ISO 8601 with time zone, ready to be sent as `received_at`. */
    val receivedAt: String,
    val createdAt: Long,
    val attempts: Int = 0,
    val nextAttemptAt: Long = 0,
)

/** Identity of a queue entry without its encrypted content. */
data class OutboxRef(val id: Long, val externalId: String)
