# Nudgely for Android

Say it once. Nudgely reminds you, nags until it's done, and keeps your phone and PC in step.

Native Kotlin (Jetpack Compose) version of the Nudgely voice reminder app. Package `dev.bkar81.nudgely`.

## What it does
- Voice capture with the phone's own speech engine, plain-English times ("call the bank tomorrow at 11", "every Monday").
- Exact alarms that ring and nag when the app is closed; Done, Snooze and Tomorrow on the notification; read-aloud with the phone's text-to-speech; spoken "done / snooze / tomorrow" reply on the alert screen.
- Today, Upcoming, Categories and Done; reminders vs notes and checklists; priority, repeat, drag order.
- Optional Google Calendar sync, using the same calendars and event fields as the Nudgely web app, so both stay in step. Categories can be shared by Gmail as Can edit or Read only.
- Offline first: everything is saved on the phone; changes sync when online.

## Build
- Android Studio (or `./gradlew bundleRelease assembleRelease`), JDK 17, compile/target SDK 36, min SDK 26.
- Release builds are shrunk and obfuscated with R8.
- `.github/workflows/build.yml` builds debug, release APK and AAB on every push to `main`, and takes emulator screenshots (normal phone, small phone with large text, dark mode) of the debug build with sample data.
- Release builds come out unsigned; they are signed with the upload key, which is kept outside this repository.

## Google sign-in
Uses Google Identity Services (AuthorizationClient). It needs Android OAuth clients in the same Google Cloud project as the web app's Client ID: one with the upload key's SHA-1 and one with the Play app signing key's SHA-1. There is no Client ID in the code.

---
Made by BYK · All Rights Reserved · No part of this software may be copied, modified, published or distributed without written permission. For permission, write to bkar.dev@gmail.com.
