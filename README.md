# Lift Log

An offline workout tracker: workout logging, routines, history, progress and body measurements, with no social features. Built with **Kotlin Multiplatform + Compose Multiplatform**, so the same UI and logic ship to Android now and iOS later.

It's the native companion to the Lift Log web app, whose source is in `web/index.html` (a single self-contained page published as a Claude artifact). Both use the same data format, so a backup made in one restores in the other.

## Features

- **Logging:** previous values, weight suggestions (double progression), PR detection, warm-up/drop/failure sets, RPE, supersets, rest timer with background alerts, a timer for timed sets, pinned exercise notes, auto warm-up sets, undo.
- **Routines:** routines with folders. Routines can be rebuilt automatically from your history, or created by the AI coach.
- **History:** weekly chart, calendar and streaks, muscle split with a body heat map, monthly and yearly reports, and a volume comparison ("about the weight of 2 grand pianos").
- **Exercises:** a 111-exercise library with Hevy-compatible names and form cues, plus custom exercises. Each exercise has progress charts (with two-exercise compare), PRs, best weight by rep count and stall warnings.
- **Measurements:** weight, body fat and tape measurements, with charts and progress photos.
- **Tools:** plate calculator, 1RM calculator, kg/lb switch, bodyweight-in-volume option, keep-screen-on.
- **Theme:** dark by default, with Light and System options in Settings.
- **Move from Hevy:** a seven-step guide in Settings (export from Hevy, import, units, routines, settings, what doesn't carry over, check and cancel). Import and routine steps tick themselves once the data is in.
- **Import and export:** imports Hevy CSV (workouts and measurements) and Lift Log JSON backups; exports Hevy-format CSV and JSON backups.
- **Coach:** answers questions using your own Anthropic API key, stored only on the phone.

## Build

- **Android:** open the folder in Android Studio and run `composeApp` on a device, or run `./gradlew :composeApp:installDebug`.
- **iOS** (later):
  ```
  brew install xcodegen
  cd iosApp && xcodegen
  open LiftLog.xcodeproj
  ```
  `iosMain/IosPlatform.kt` lists the remaining iOS hooks to wire up: file picker, photo picker and notifications.

## Layout

```
composeApp/src/commonMain   shared: model, SQLDelight storage, logic (stats, import/export, coach), Compose UI
composeApp/src/androidMain  Activity, file/photo pickers, rest alarm notification, keep-screen-on
composeApp/src/iosMain      UIViewController entry point and iOS platform starter
iosApp/                     XcodeGen spec and SwiftUI host
web/index.html              the Lift Log web app (same features, data in your Claude account)
```

Data is stored as JSON documents in a single SQLite table. Each document is a workout, routine, custom exercise, measurement, setting, pin or the active workout, in the same shape the web app uses, so cloud sync can be added later without migrating anything.

## iPhone (free Apple ID, from Xcode)

1. Pull the latest code, then open `iosApp/LiftLog.xcodeproj` in Xcode.
2. Select the **LiftLog** target, then **Signing & Capabilities**, and pick your personal team.
3. Plug in the iPhone, pick it as the run destination, and press **Run**. The first build takes a while:
   Gradle compiles the shared Kotlin code (it uses Android Studio's Java if `JAVA_HOME` isn't set).
4. On the iPhone, trust the developer once under **Settings > General > VPN & Device Management**.

Apps signed with a free Apple ID stop opening after 7 days: plug in and press Run again (your data stays).
Home-screen widgets and the lock-screen workout card need a paid Apple Developer account.
The iOS workflow (Actions > iOS app) builds the app, runs it in the simulator and regenerates the project with XcodeGen.
