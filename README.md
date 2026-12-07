# Matchday Tips (Android)

A small native Android app built with Kotlin and Jetpack Compose. The app uses a notebook-inspired interface and opens the Football Whispers daily tips page in the browser.

## Build

- JDK 17
- Android SDK Platform 35
- Gradle 8.9

Run: `gradle :app:assembleDebug`

The APK is created at `app/build/outputs/apk/debug/app-debug.apk`.

GitHub Actions builds the debug APK on pushes to `main`/`master` and on manual workflow dispatch. Download it from the workflow run's Artifacts section.

This app links to third-party content and does not reproduce or guarantee predictions. Betting involves risk and is subject to local law and age restrictions. Store distribution approval is not guaranteed.
