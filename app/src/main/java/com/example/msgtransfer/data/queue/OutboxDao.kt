package com.example.msgtransfer.data.queue

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
abstract class OutboxDao {

    @Insert
    abstract suspend fun insert(item: OutboxEntity): Long

    /** The queue is strictly first in, first out. */
    @Query("SELECT * FROM outbox ORDER BY id LIMIT 1")
    abstract suspend fun head(): OutboxEntity?

    @Query("DELETE FROM outbox WHERE id = :id")
    abstract suspend fun delete(id: Long): Int

    @Query("DELETE FROM outbox")
    abstract suspend fun clearOutbox(): Int

    @Query("UPDATE outbox SET attempts = :attempts, nextAttemptAt = :nextAttemptAt WHERE id = :id")
    abstract suspend fun scheduleRetry(id: Long, attempts: Int, nextAttemptAt: Long): Int

    @Query("SELECT id, externalId FROM outbox WHERE createdAt < :threshold")
    abstract suspend fun createdBefore(threshold: Long): List<OutboxRef>

    @Query("SELECT MIN(createdAt) FROM outbox")
    abstract suspend fun oldestCreatedAt(): Long?

    @Query("SELECT COUNT(*) FROM outbox")
    abstract fun countFlow(): Flow<Int>

    @Insert
    protected abstract suspend fun insertEvent(event: DeliveryEventEntity): Long

    @Query(
        "DELETE FROM delivery_events WHERE id NOT IN " +
            "(SELECT id FROM delivery_events ORDER BY id DESC LIMIT :keep)"
    )
    protected abstract suspend fun trimEvents(keep: Int): Int

    @Query("SELECT * FROM delivery_events ORDER BY id DESC LIMIT :limit")
    abstract fun latestEvents(limit: Int): Flow<List<DeliveryEventEntity>>

    /** Adds a log entry and keeps only the newest [MAX_EVENTS]. */
    @Transaction
    open suspend fun addEvent(event: DeliveryEventEntity) {
        insertEvent(event)
        trimEvents(MAX_EVENTS)
    }

    /** Deletes expired entries and logs each of them in one transaction. */
    @Transaction
    open suspend fun expire(items: List<OutboxRef>, now: Long) {
        for (item in items) {
            delete(item.id)
            insertEvent(
                DeliveryEventEntity(
                    at = now,
                    code = EventCode.EXPIRED.name,
                    externalId = item.externalId,
                )
            )
        }
        trimEvents(MAX_EVENTS)
    }

    companion object {
        const val MAX_EVENTS = 50
    }
}

/** Writes a delivery log entry. Only the code, the HTTP status and `external_id` are recorded. */
suspend fun OutboxDao.log(code: EventCode, httpStatus: Int? = null, externalId: String? = null) {
    addEvent(
        DeliveryEventEntity(
            at = System.currentTimeMillis(),
            code = code.name,
            httpStatus = httpStatus,
            externalId = externalId,
        )
    )
}
