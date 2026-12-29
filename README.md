# MultiChat

MultiChat is an Android app for using multiple WhatsApp Web accounts in isolated sessions.

## Features

- Separate WhatsApp Web session profile for every account
- Three-column account grid
- Account creation, renaming, and deletion
- Home and Settings icon controls
- PIN app lock with hidden input and optional visibility
- Screenshot blocking
- Chat notification permission support
- Desktop/mobile WebView mode
- Dark interface
- Persistent account names and account count

## Requirements

- Android 7.0 (API 24) or later
- Android System WebView with multi-profile support
- Microphone permission for WhatsApp voice notes

## Build

Open the project in Android Studio or run:

```powershell
gradle assembleDebug
```

The debug APK is generated at:

```text
app/build/outputs/apk/debug/app-debug.apk
```

## CI

GitHub Actions builds and uploads the debug APK on pushes and manual workflow runs.

## Privacy

Account sessions are stored in separate Android System WebView profiles. MultiChat does not include a separate backend or collect account credentials itself.
