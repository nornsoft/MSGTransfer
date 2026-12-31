# MSGTransfer

Android app that forwards incoming SMS from your own device to your Telegram account through the bot [@Superbupertransferbot](https://t.me/Superbupertransferbot).

The interface is available in English and Russian.

## Features

- Device linking with a one-time code from the bot.
- A queue that retries sending when there is no connection.
- Optional exclusion of verification codes and bank SMS (they are forwarded by default).
- Sender number masking.
- Important actions are confirmed with biometrics or the screen lock.

## Privacy

- The sender, text and time of receipt of each SMS are sent to the server `superbot.filesdriver.ru` and then to Telegram. The app does not work without this server.
- The device model is sent to the server during linking.
- The queue and the token are stored encrypted on the device.
- The app asks the same server whether a new version is out. No token or user data is sent with this request. The app does not download or install updates.
- No ads or analytics.

## Build

You need JDK 17 or newer and the Android SDK.

```
./gradlew :app:assembleRelease
```

Without a signing key the APK is unsigned.

## License

[MIT](LICENSE)
