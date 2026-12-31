# CLAUDE.md: MSGTransfer

Android app, applicationId `io.github.nornsoft.msgtransfer`, namespace and code package `com.example.msgtransfer` (minSdk 24, target/compile 37, Kotlin 2.2.10, Compose, Room, WorkManager, DataStore). Forwards device SMS to one Telegram user via the server in [BOT.MD](BOT.MD). Source of truth for the API: BOT.MD. Use only `/api/v1/bind` and `/api/v1/messages`; the only other requests are the static update files in `/version/`.

Invariant: a message leaves the device only if `AppSettings.active` (consent && bound && forwardingEnabled), and only through the outbox.

## Token economy
- Go straight to files from the map below; grep first, then read line ranges.
- Don't re-read files or re-read after edits. Keep replies short: result and risks only.
- Exclusion: do not browse, search, list or index `tools/python/` (portable Python runtime). Use it only via `tools\python\python.exe` when a script needs it.

## Structure (`app/src/main/java/com/example/msgtransfer/`)
- `MainActivity.kt`: Compose host, owner auth gate. `MsgTransferApp.kt`: singletons `settings`, `outbox`, `cipher`, `api`, `scheduler`, `updates`, `appScope`.
- `sms/`: `SmsReceiver` (BROADCAST_SMS), `SmsIntake`, `SenderMasker`, `SensitiveClassifier`.
- `data/api/`: `BotApi`, `HttpBotApi`, `ApiResponseMapper` (HTTP to outcome), `BindCode`.
- `data/queue/`: Room `AppDatabase`, `OutboxDao`, `OutboxEntity`, `DeliveryEventEntity`.
- `data/crypto/`: `KeystoreCipher` (AES-GCM, Keystore). `data/settings/`: `SettingsStore` (DataStore).
- `work/`: `SendWorker`, `SendScheduler`, `Backoff`. `security/`: `OwnerAuth`, `OwnerSession`, `DeviceChecks` (screen lock, SMS permission). `ui/`: screens, `Components` (shared composables), `AppViewModel`, `theme/`.
- `update/`: `UpdateManifest` (signature and field checks, embedded `UpdateKey`), `UpdateClient` (version check only, no download or install). UI: `ui/UpdateCard.kt`, state in `AppViewModel.update`.
- Manifest, `res/xml/` (backup, extraction, network security), `keepRules/rules.keep` (AGP picks it up automatically).
- Tests: `app/src/test/` (JVM JUnit 4, `org.json`, no Robolectric). `androidTest/` has only the template test.
- Versions only in `gradle/libs.versions.toml`.

## Build and test (Windows: `gradlew.bat`)
- `:app:assembleDebug`, `:app:testDebugUnitTest`, one class: `--tests "<fqcn>"`, `:app:connectedDebugAndroidTest` (needs device).
- Keep in `gradle.properties`: `-Dfile.encoding=COMPAT` (non-ASCII user profile breaks forked test JVMs), `android.overridePathCheck=true`.

## Release
- Version: `versionCode`/`versionName` in `app/build.gradle.kts` must match `version_code`/`version_name` in `version/manifest.json`. `versionName` = `1.0.<versionCode>` from the first published update on.
- `:app:assembleRelease` signs with `%USERPROFILE%\.msgtransfer\signing.properties` + `release.p12`. If they are missing the APK is unsigned: never publish it. Never regenerate, print or copy these keys into the project.
- Artifact: `version/MSGTransfer_<versionName>.apk`. Manifest fields: `version_code`, `version_name`, `download_url`, `size`, `sha256` (lowercase hex). UTF-8 without BOM.
- Sign the final manifest: `openssl dgst -sha256 -sign $env:MANIFEST_KEY -out version/manifest.json.sig version/manifest.json` (EC P-256, DER). Any later edit invalidates the signature. Public key: `manifest_public.pem` in the same key folder.
- Tools: `C:\Program Files\Git\usr\bin\openssl.exe` (not in PATH), `apksigner.bat` in `<sdk>\build-tools\36.0.0`.
- FTP password only from `$env:FTP_PASS`; never print or store it.

## Code rules
- No new frameworks or libraries without an explicit request.
- Follow the existing ViewModel + Compose, Room/DataStore, WorkManager architecture; `kotlin.code.style=official`.
- Work that must outlive the screen runs on `app.appScope`. Sending happens only in `SendWorker`.
- Error branching lives in `ApiResponseMapper`, not in UI or worker.

## Security (non-negotiable)
- Never log or crash-report: device token, SMS text, sender numbers, binding codes. Delivery log keeps only event code, HTTP status, `external_id`.
- Sender and text are stored only encrypted (`KeystoreCipher`). Never store the token or content in plaintext.
- Requests must never contain `chat_id`, `telegram_chat_id`, `user_id`, `recipient`, `chat` (422).
- HTTPS only, no cleartext, `instanceFollowRedirects = false`.
- `allowBackup="false"`; both backup XMLs exclude all domains. Keep them so.
- Owner-sensitive actions (bind, enable forwarding, unbind, sensitive/mask flags) require `ownerConfirmed()` (secure lock + fresh `OwnerSession`). Disabling forwarding does not.
- Don't weaken `BROADCAST_SMS` on `SmsReceiver`. Don't re-add removed permissions (`WAKE_LOCK`, `FOREGROUND_SERVICE`, `RECEIVE_BOOT_COMPLETED`, `USE_FINGERPRINT`) without a matching code path.

- Updates: the app only reports a new version. Never add APK download or install (F-Droid policy) or `REQUEST_INSTALL_PACKAGES`. Verify the manifest signature before parsing it. Update requests carry no token or user data. Replacing the manifest key pair requires a release signed with the old key that embeds the new `UpdateKey`.

## Delivery invariants
- `external_id`: UUID, created once, reused on every retry, `[A-Za-z0-9._:-]`, 1–191 chars.
- Remove outbox entry only on: 200 (`sent`/`filtered`/`duplicate`), 400/413/415/422 (`Rejected`), 403 `forwarding_disabled`, token reset.
- Clear token only on 401 or 403 `device_inactive`. Keep it on 5xx and network errors.
- Branch on HTTP status and `error_code`, never on `message`.
- Client rate limit: 30 req/min (`MIN_INTERVAL_MS`); server allows 35.
- Backoff: `Backoff` object (5 s exponential, cap 5 min); honor `Retry-After` and `details.retry_after`. Don't add new delay logic.
- TTL 24 h (`SendWorker.TTL_MS`). Run budget 8 min. `text` ≤ 20000 chars (Telegram gets 3000). Body ≤ 128 KiB.
- `SendWorker.mutex` and `lastRequestAt` are process-wide on purpose.

## Known gaps
- Updates are checked only while the app is open (at most every 6 h after a successful check, or manually in settings); no background check or notification.
- `NotificationListenerService` not implemented.
- `HttpBotApi.send` hardcodes `"type": "sms"`; pass type from `OutgoingMessage` when adding notifications.
- Not verified on live server: real `sent`/`filtered`, real 502 retry.
