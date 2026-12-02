# QRIS Soundbox Alpha 0.1.0

Native Kotlin/XML project, minSdk 24, targetSdk 34. Push to GitHub; Actions workflow `Build Android APK` builds a debug APK on every push to main or via manual dispatch. Download artifact `QRIS-Soundbox-Alpha-APK`.

Alpha includes Notification Access shortcut, TTS smoke test, strict package whitelist (empty by default), notification debug logs, amount extraction, 10-second in-memory deduplication, and experimental TLV/CRC helper. Room history, QR display/scanning, full settings and transaction-to-TTS integration are not yet implemented. Do not use experimental static-to-dynamic conversion for real payments.

## Tester notes

This is an early technical alpha. First verify installation, app launch, Notification Access permission, and Indonesian text-to-speech. Payment notification recognition is not enabled until exact merchant package IDs are added to `MerchantConfig.kt`; test with non-production transactions only.


V2.1 beta: QRIS-first home, merchant source app selection, detected notification source list. Build trigger after Kotlin compile fix.


V2.1.1 beta ANR fix: app discovery and QR image decoding moved off the UI thread; merchant source list uses a searchable lazy ListView.

Build note: corrected EditText single-line configuration for V2.1.1.


V2.2 beta: merchant app list now uses explicit dark text, white rows, and visible ON/OFF switches instead of theme-dependent default text rows.


V2.3 Payment Engine beta: selected merchant notifications are filtered for payment context plus successful status, amounts are parsed, validated detections are stored locally (up to 200 records), and Android TextToSpeech announces the amount. History is device-local. Notification text is not stored. This is beta notification-based detection, not independent bank/payment verification; verify transactions in the official merchant app.
