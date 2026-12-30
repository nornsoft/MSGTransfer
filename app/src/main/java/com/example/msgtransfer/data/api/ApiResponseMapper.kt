package com.example.msgtransfer.data.api

import org.json.JSONException
import org.json.JSONObject

/**
 * Turns an HTTP response of the server into the reaction the client must take.
 * Branches on the HTTP status and `error_code` only, never on `message`.
 */
object ApiResponseMapper {

    private val TOKEN_PATTERN = Regex("^[A-Za-z0-9._~+/=-]{16,512}$")

    fun mapBind(status: Int, body: String, retryAfterHeader: String?): BindOutcome {
        val json = parse(body)
        return when {
            status == 200 -> {
                val token = json?.optString("device_token").orEmpty()
                if (json?.optString("status") == "ok" && TOKEN_PATTERN.matches(token)) {
                    BindOutcome.Success(token)
                } else {
                    BindOutcome.ServerError
                }
            }

            status == 400 && errorCode(json) == "invalid_code" -> BindOutcome.InvalidCode
            status == 429 -> BindOutcome.RateLimited(retryAfterSeconds(json, retryAfterHeader))
            status in 400..499 -> BindOutcome.ClientError
            else -> BindOutcome.ServerError
        }
    }

    fun mapSend(status: Int, body: String, retryAfterHeader: String?): SendOutcome {
        val json = parse(body)
        val retryAfter = retryAfterSeconds(json, retryAfterHeader)
        return when (status) {
            200 -> {
                val duplicate = json?.optBoolean("duplicate", false) ?: false
                when (json?.optString("status")) {
                    "sent" -> SendOutcome.Delivered(DeliveryKind.SENT, duplicate)
                    "filtered" -> SendOutcome.Delivered(DeliveryKind.FILTERED, duplicate)
                    // An unreadable 200 is retried: the same external_id cannot produce a duplicate.
                    else -> SendOutcome.Retry(status, null)
                }
            }

            401 -> SendOutcome.TokenRejected(status)
            403 -> when (errorCode(json)) {
                "device_inactive" -> SendOutcome.TokenRejected(status)
                "forwarding_disabled" -> SendOutcome.ForwardingDisabled(status)
                // The token is cleared only for the two documented cases.
                else -> SendOutcome.Retry(status, retryAfter)
            }

            409 -> SendOutcome.InProgress(status)
            400, 413, 415, 422 -> SendOutcome.Rejected(status)
            429 -> SendOutcome.RateLimited(status, retryAfter)
            else -> SendOutcome.Retry(status, retryAfter)
        }
    }

    /** `details.retry_after` wins over the `Retry-After` header. Both are seconds. */
    internal fun retryAfterSeconds(json: JSONObject?, header: String?): Long? {
        val fromBody = json?.optJSONObject("details")?.optLong("retry_after", 0L) ?: 0L
        if (fromBody > 0) return fromBody
        return header?.trim()?.toLongOrNull()?.takeIf { it > 0 }
    }

    private fun errorCode(json: JSONObject?): String? =
        json?.optString("error_code")?.takeIf { it.isNotEmpty() }

    private fun parse(body: String): JSONObject? = try {
        JSONObject(body)
    } catch (e: JSONException) {
        null
    }
}
