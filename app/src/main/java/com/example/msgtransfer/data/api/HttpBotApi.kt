package com.example.msgtransfer.data.api

import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.URL
import javax.net.ssl.HttpsURLConnection

/** [BotApi] over `HttpsURLConnection`. Nothing from a request or a response is logged. */
class HttpBotApi(private val baseUrl: String = BASE_URL) : BotApi {

    override fun bind(code: String, deviceName: String): BindOutcome {
        val body = JSONObject()
            .put("code", code)
            .put("device_name", deviceName)
            .toString()
        val response = post("/api/v1/bind", body, token = null) ?: return BindOutcome.NetworkError
        return ApiResponseMapper.mapBind(response.status, response.body, response.retryAfter)
    }

    override fun send(token: String, message: OutgoingMessage): SendOutcome {
        val body = JSONObject()
            .put("external_id", message.externalId)
            .put("type", "sms")
            .put("sender", message.sender)
            .put("text", message.text)
            .put("received_at", message.receivedAt)
            .toString()
        val response = post("/api/v1/messages", body, token)
            ?: return SendOutcome.Retry(httpStatus = null, retryAfterSeconds = null)
        return ApiResponseMapper.mapSend(response.status, response.body, response.retryAfter)
    }

    /**
     * Returns null on a network error or a timeout. After a complete response the connection is
     * left open for reuse, so a queue of messages does not need a TLS handshake for each one.
     */
    private fun post(path: String, json: String, token: String?): HttpResponse? {
        var connection: HttpsURLConnection? = null
        return try {
            val payload = json.toByteArray(Charsets.UTF_8)
            connection = (URL(baseUrl + path).openConnection() as HttpsURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                doOutput = true
                useCaches = false
                // The token must never follow a redirect to another address.
                instanceFollowRedirects = false
                setRequestProperty("Content-Type", "application/json")
                setRequestProperty("Accept", "application/json")
                if (token != null) setRequestProperty("Authorization", "Bearer $token")
                setFixedLengthStreamingMode(payload.size)
            }
            connection.outputStream.use { it.write(payload) }
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val body = stream?.use { readLimited(it) }.orEmpty()
            HttpResponse(status, body, connection.getHeaderField("Retry-After"))
        } catch (e: IOException) {
            connection?.disconnect()
            null
        }
    }

    private fun readLimited(stream: InputStream): String {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(8 * 1024)
        while (out.size() < MAX_RESPONSE_BYTES) {
            val read = stream.read(buffer, 0, minOf(buffer.size, MAX_RESPONSE_BYTES - out.size()))
            if (read < 0) break
            out.write(buffer, 0, read)
        }
        return String(out.toByteArray(), Charsets.UTF_8)
    }

    private class HttpResponse(val status: Int, val body: String, val retryAfter: String?)

    companion object {
        const val BASE_URL = "https://superbot.filesdriver.ru"
        private const val CONNECT_TIMEOUT_MS = 15_000
        private const val READ_TIMEOUT_MS = 30_000
        private const val MAX_RESPONSE_BYTES = 64 * 1024
    }
}
