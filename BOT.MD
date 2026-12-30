# BOT.MD — server contract for the Android client

The Android app reads SMS and notifications and sends them to the server. The server forwards them to Telegram, to a single linked user.

Base URL: `https://superbot.filesdriver.ru`. API v1, prefix `/api/v1/`. Only `bind` and `messages` are used. The legacy `/api/bind` and `/api/messages` paths must not be used in the new client.

Telegram bot: name `superpuperbot`, username `@Superbupertransferbot`, link https://t.me/Superbupertransferbot. The user opens it and sends `/bind` to get a binding code. Other commands: `/start`, `/help`, `/devices`, `/status`, `/privacy`, `/unbind <all|device_id>`, `/stop`.

## General rules

- HTTPS only. JSON body, UTF-8, `Content-Type: application/json`. Body max 128 KiB.
- Time in ISO 8601 with time zone: `2026-10-17T13:02:00+05:00`.
- All methods are POST. The request never specifies a recipient; the server resolves it from the token.
- Error: `{"status":"error","error_code":"...","message":"...","details":{...}}`. Branch on HTTP status and `error_code`, not on `message`.
- The fields `chat_id`, `telegram_chat_id`, `user_id`, `recipient`, `chat` are forbidden in requests (422).

## 1. Binding: `POST /api/v1/bind` (no authorization)

1. The user sends `/bind` to the bot and receives an 8-digit code. The code is valid for 3 minutes and is single-use.
2. Request:
```json
{"code":"12345678","device_name":"Pixel 8","device_fingerprint":"optional"}
```
- `code`: exactly 8 digits.
- `device_name`: non-empty after trim, up to 191 characters.
- `device_fingerprint`: optional, up to 191 characters.

Response 200: `{"status":"ok","device_token":"<128 hex>"}`.
The token is returned **only once**. Store it in Android Keystore or EncryptedSharedPreferences. Never log it.

| HTTP | error_code | Action |
|---|---|---|
| 400 | `invalid_code` | code is wrong, expired or already used: ask the user for a new `/bind` |
| 400 | `validation_failed` | fix the fields |
| 400/415 | `invalid_json` / `unsupported_media_type` | client error |
| 429 | `rate_limited` | limit is 4 attempts per 10 minutes per IP. Wait `details.retry_after` (seconds) |

Every attempt, including a failed one, counts against the limit.

## 2. Sending: `POST /api/v1/messages`

Header: `Authorization: Bearer <device_token>`.

```json
{"external_id":"<uuid>","type":"sms","sender":"+790****4567","app_package":"com.android.mms","text":"Text","received_at":"2026-10-17T13:02:00+05:00"}
```

| Field | Req. | Rules |
|---|---|---|
| `external_id` | yes | 1–191 characters, `[A-Za-z0-9._:-]`, unique per device. Use a UUID |
| `type` | yes | `sms`, `mms`, `rcs`, `notification`, `other` |
| `sender` | yes | up to 191 characters |
| `text` | yes | non-empty, up to 20000 characters. Telegram receives up to 3000 |
| `received_at` | yes | ISO 8601 with time zone |
| `app_package` | no | `com.example.app`; an invalid value is ignored |

### Success, HTTP 200 (flat JSON, no `data` wrapper)

- `{"status":"sent"}`: delivered to Telegram.
- `{"status":"filtered"}`: filtered out by the user's `/privacy` setting (codes, bank messages). This is final; do not retry.
- With `"duplicate":true` added: this `external_id` was already processed and nothing was resent. Treat as success.

### Errors and client reaction

| HTTP | error_code | Reaction |
|---|---|---|
| 401 | `unauthorized` | wipe the token, show the binding screen |
| 403 | `device_inactive` | wipe the token, show the binding screen |
| 403 | `forwarding_disabled` | the user ran `/stop` or blocked the bot. Do not retry, show the status |
| 409 | `in_progress` | the same `external_id` is being processed right now. Retry in a few seconds |
| 413 / 415 | — | client error, do not retry |
| 422 | `validation_failed` | field error (`details`). Do not retry as is; remove the message from the queue |
| 429 | `rate_limited` | pause for `details.retry_after` (seconds), then retry |
| 502 | `telegram_unavailable` | not delivered. Retry with the **same** `external_id` and backoff |
| network / timeout / 5xx | — | retry with the same `external_id` and backoff. This is safe: no duplicate will be sent |

## 3. Client rules

- Limit: at most 35 requests per minute per device. Use an outgoing queue (Room/WorkManager) at no more than ~30/min.
- Create `external_id` once per message and keep it in the queue. All retries use the same value. Remove the queue entry only after 200, 422, 403 `forwarding_disabled`, or a token reset.
- Retries: exponential backoff (e.g. 5 s → 5 min). Respect `Retry-After` and `details.retry_after`.
- Clear the token only after 401 or 403 `device_inactive`. On 5xx and network errors keep it.
- Do not write tokens, SMS texts or binding codes to logs or crash reports.
- Receiving: `RECEIVE_SMS` and `NotificationListenerService`. Background work needs a foreground service or WorkManager, plus a request for the battery-optimization exemption.
- Masking the number in `sender` is the client's decision. The server does not store message text or number; the delivery log keeps only status and `external_id`.

## 4. Server check

`POST /health` returns 200 `{"status":"ok","database":"ok"}`. GET returns 405 by design.

## 5. Not verified on the live server

A real send (`sent`, `filtered`) was not tested without a production token. Retry after 502 is implemented in code, but it has not been run against a real Telegram failure.
