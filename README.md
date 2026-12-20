# Muse Profiles

Android browser for https://muse.ai with multiple fully isolated profiles
(separate logins, cookies, localStorage and cache per profile).

Stack: Kotlin, Jetpack Compose (Material 3), Hilt, Room, DataStore, androidx.webkit.

## Build

Requirements: Android Studio Ladybug (2024.2) or newer, JDK 17, Android SDK 35.

1. Open this folder in Android Studio and wait for Gradle sync
   (Studio downloads Gradle 8.9 from `gradle/wrapper/gradle-wrapper.properties`).
2. Run on a device or emulator (Android 8.0 / API 26 or newer), or build an APK:
   - Android Studio: Build > Build Bundle(s) / APK(s) > Build APK(s)
   - Terminal: `gradle wrapper` once, then `./gradlew assembleDebug`
3. The APK is at `app/build/outputs/apk/debug/app-debug.apk`.
   Copy it to your phone and install it (allow "install unknown apps").

## How isolation works

Each profile gets its own `androidx.webkit` Profile (`WebViewCompat.setProfile`),
so cookies, storage and cache are separate. Deleting a profile wipes its data and
removes the Profile via `ProfileStore.deleteProfile`.

This needs a recent Android System WebView that supports `WebViewFeature.MULTI_PROFILE`.
If it is not supported, the app shows a warning banner and falls back to a single shared
cookie jar that is cleared whenever you switch profiles (so only one account is signed in
at a time). Updating "Android System WebView" in the Play Store enables real isolation.

## Project layout

```
app/src/main/java/app/muse/profiles/
  MainActivity.kt, MuseApp.kt     entry point, app lock (biometric)
  data/                           Room (profiles), DataStore (settings), repository
  di/                             Hilt module
  web/                            BrowserTab (WebView + profile), TabManager (pool)
  ui/home, ui/browser, ui/settings, ui/components, ui/theme
  util/                           helpers
```

## Notes

- Downloads go to the app's own Downloads folder (no storage permission needed).
  `blob:` downloads are not supported by DownloadManager.
- Camera/microphone requests from a site show an Allow/Deny dialog, then the Android prompt.
- "Only allow muse.ai" in Settings blocks navigation to other domains.
