package com.example.msgtransfer.data.api

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs

/** Client for the two server methods used by the app. Calls block; run them off the main thread. */
interface BotApi {
    fun bind(code: String, deviceName: String): BindOutcome
    fun send(token: String, message: OutgoingMessage): SendOutcome
}

data class OutgoingMessage(
    val externalId: String,
    val sender: String,
    val text: String,
    /** ISO 8601 with time zone, see [ReceivedAt]. */
    val receivedAt: String,
)

sealed interface BindOutcome {
    data class Success(val token: String) : BindOutcome

    /** The code is wrong, expired or already used. */
    data object InvalidCode : BindOutcome
    data class RateLimited(val retryAfterSeconds: Long?) : BindOutcome

    /** The server rejected the request itself (validation, JSON, media type). */
    data object ClientError : BindOutcome
    data object ServerError : BindOutcome
    data object NetworkError : BindOutcome
}

enum class DeliveryKind { SENT, FILTERED }

sealed interface SendOutcome {
    /** HTTP 200: final, the queue entry is removed. */
    data class Delivered(val kind: DeliveryKind, val duplicate: Boolean) : SendOutcome

    /** 401 or 403 `device_inactive`: the token is no longer valid. */
    data class TokenRejected(val httpStatus: Int) : SendOutcome

    /** 403 `forwarding_disabled`: the owner stopped forwarding in the bot. */
    data class ForwardingDisabled(val httpStatus: Int) : SendOutcome

    /** 409: the same `external_id` is being processed right now. */
    data class InProgress(val httpStatus: Int) : SendOutcome

    /** Client error that a retry cannot fix: the entry is removed. */
    data class Rejected(val httpStatus: Int) : SendOutcome
    data class RateLimited(val httpStatus: Int, val retryAfterSeconds: Long?) : SendOutcome

    /** Not delivered, safe to retry with the same `external_id`. [httpStatus] is null for network errors. */
    data class Retry(val httpStatus: Int?, val retryAfterSeconds: Long?) : SendOutcome
}

/** The 8-digit code issued by the bot for `/bind`. */
object BindCode {
    const val LENGTH = 8

    /** Keeps ASCII digits only and cuts the input to [LENGTH]. */
    fun sanitize(input: String): String = input.filter { it in '0'..'9' }.take(LENGTH)

    fun isValid(code: String): Boolean = code.length == LENGTH && code.all { it in '0'..'9' }
}

/** Formats `received_at` as `2026-10-17T13:02:00+05:00`. */
object ReceivedAt {
    fun format(millis: Long, timeZone: TimeZone = TimeZone.getDefault()): String {
        val local = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US)
            .apply { this.timeZone = timeZone }
            .format(Date(millis))
        val offsetMinutes = timeZone.getOffset(millis) / 60_000
        val sign = if (offsetMinutes < 0) '-' else '+'
        val absolute = abs(offsetMinutes)
        return String.format(Locale.US, "%s%c%02d:%02d", local, sign, absolute / 60, absolute % 60)
    }
}
