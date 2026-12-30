package com.example.msgtransfer.data.api

import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.TimeZone

class ApiResponseMapperTest {

    private val token = "0123456789abcdef".repeat(8)

    private fun error(code: String, details: String = "{}") =
        """{"status":"error","error_code":"$code","message":"text","details":$details}"""

    // --- bind ---

    @Test
    fun bind_ok_returnsToken() {
        val body = """{"status":"ok","device_token":"$token"}"""
        assertEquals(BindOutcome.Success(token), ApiResponseMapper.mapBind(200, body, null))
    }

    @Test
    fun bind_okWithoutUsableToken_isServerError() {
        assertEquals(BindOutcome.ServerError, ApiResponseMapper.mapBind(200, """{"status":"ok"}""", null))
        assertEquals(
            BindOutcome.ServerError,
            ApiResponseMapper.mapBind(200, """{"status":"ok","device_token":"a b"}""", null),
        )
        assertEquals(BindOutcome.ServerError, ApiResponseMapper.mapBind(200, "<html>", null))
    }

    @Test
    fun bind_invalidCode() {
        assertEquals(
            BindOutcome.InvalidCode,
            ApiResponseMapper.mapBind(400, error("invalid_code"), null),
        )
    }

    @Test
    fun bind_otherClientErrors() {
        assertEquals(
            BindOutcome.ClientError,
            ApiResponseMapper.mapBind(400, error("validation_failed"), null),
        )
        assertEquals(
            BindOutcome.ClientError,
            ApiResponseMapper.mapBind(415, error("unsupported_media_type"), null),
        )
    }

    @Test
    fun bind_rateLimited_readsRetryAfter() {
        assertEquals(
            BindOutcome.RateLimited(600),
            ApiResponseMapper.mapBind(429, error("rate_limited", """{"retry_after":600}"""), null),
        )
        assertEquals(
            BindOutcome.RateLimited(120),
            ApiResponseMapper.mapBind(429, error("rate_limited"), "120"),
        )
        assertEquals(BindOutcome.RateLimited(null), ApiResponseMapper.mapBind(429, "", null))
    }

    @Test
    fun bind_serverErrors() {
        assertEquals(BindOutcome.ServerError, ApiResponseMapper.mapBind(500, "", null))
        assertEquals(BindOutcome.ServerError, ApiResponseMapper.mapBind(302, "", null))
    }

    // --- messages ---

    @Test
    fun send_sentAndFiltered_areFinal() {
        assertEquals(
            SendOutcome.Delivered(DeliveryKind.SENT, duplicate = false),
            ApiResponseMapper.mapSend(200, """{"status":"sent"}""", null),
        )
        assertEquals(
            SendOutcome.Delivered(DeliveryKind.FILTERED, duplicate = false),
            ApiResponseMapper.mapSend(200, """{"status":"filtered"}""", null),
        )
    }

    @Test
    fun send_duplicate_isSuccess() {
        assertEquals(
            SendOutcome.Delivered(DeliveryKind.SENT, duplicate = true),
            ApiResponseMapper.mapSend(200, """{"status":"sent","duplicate":true}""", null),
        )
    }

    @Test
    fun send_unreadableSuccess_isRetried() {
        assertEquals(SendOutcome.Retry(200, null), ApiResponseMapper.mapSend(200, "", null))
        assertEquals(
            SendOutcome.Retry(200, null),
            ApiResponseMapper.mapSend(200, """{"status":"queued"}""", null),
        )
    }

    @Test
    fun send_tokenIsRejectedOnlyFor401AndDeviceInactive() {
        assertEquals(
            SendOutcome.TokenRejected(401),
            ApiResponseMapper.mapSend(401, error("unauthorized"), null),
        )
        assertEquals(
            SendOutcome.TokenRejected(403),
            ApiResponseMapper.mapSend(403, error("device_inactive"), null),
        )
        assertEquals(SendOutcome.Retry(403, null), ApiResponseMapper.mapSend(403, "", null))
    }

    @Test
    fun send_forwardingDisabled() {
        assertEquals(
            SendOutcome.ForwardingDisabled(403),
            ApiResponseMapper.mapSend(403, error("forwarding_disabled"), null),
        )
    }

    @Test
    fun send_branchesOnErrorCode_notOnMessage() {
        val body = """{"status":"error","error_code":"other","message":"device_inactive"}"""
        assertEquals(SendOutcome.Retry(403, null), ApiResponseMapper.mapSend(403, body, null))
    }

    @Test
    fun send_inProgress() {
        assertEquals(
            SendOutcome.InProgress(409),
            ApiResponseMapper.mapSend(409, error("in_progress"), null),
        )
    }

    @Test
    fun send_clientErrors_areNotRetried() {
        for (status in listOf(400, 413, 415, 422)) {
            assertEquals(SendOutcome.Rejected(status), ApiResponseMapper.mapSend(status, "", null))
        }
    }

    @Test
    fun send_rateLimited_prefersBodyOverHeader() {
        assertEquals(
            SendOutcome.RateLimited(429, 30),
            ApiResponseMapper.mapSend(429, error("rate_limited", """{"retry_after":30}"""), "90"),
        )
        assertEquals(
            SendOutcome.RateLimited(429, 90),
            ApiResponseMapper.mapSend(429, error("rate_limited"), " 90 "),
        )
        assertEquals(
            SendOutcome.RateLimited(429, null),
            ApiResponseMapper.mapSend(429, error("rate_limited"), "Wed, 21 Oct 2026 07:28:00 GMT"),
        )
    }

    @Test
    fun send_serverErrors_areRetried() {
        assertEquals(
            SendOutcome.Retry(502, null),
            ApiResponseMapper.mapSend(502, error("telegram_unavailable"), null),
        )
        assertEquals(SendOutcome.Retry(500, null), ApiResponseMapper.mapSend(500, "<html>", null))
        assertEquals(SendOutcome.Retry(503, 15), ApiResponseMapper.mapSend(503, "", "15"))
    }

    // --- request format ---

    @Test
    fun receivedAt_isIso8601WithTimeZone() {
        assertEquals(
            "1970-01-01T05:00:00+05:00",
            ReceivedAt.format(0L, TimeZone.getTimeZone("GMT+05:00")),
        )
        assertEquals(
            "1969-12-31T20:30:00-03:30",
            ReceivedAt.format(0L, TimeZone.getTimeZone("GMT-03:30")),
        )
        assertEquals("1970-01-01T00:00:00+00:00", ReceivedAt.format(0L, TimeZone.getTimeZone("UTC")))
    }
}
