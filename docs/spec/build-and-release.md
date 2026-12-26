# Build and release

Text from the owner's spec of Dec 20, 2026. A quoted note marks what changed since; where the two differ, the note wins.

How versions and releases work: [README](../../README.md#versions-and-releases).

## Tech stack and project setup

Use the same stack as `item-tracker` (version 0.6.1 at the time of writing). Copy its files and change only the names below. Add no new libraries unless a feature can’t be built without one.

| Item | Value |
| --- | --- |
| Language / UI | Kotlin, Jetpack Compose, Material 3 |
| Build | Gradle 9.1, Android Gradle Plugin 9.0.1 (built-in Kotlin), Compose compiler plugin 2.2.10, Java 17 target |
| SDK levels | minSdk 26, targetSdk 36, compileSdk 36 |
| Package / applicationId | `com.nagminder.app` |
| App name | NagMinder |
| Storage | One JSON file in app storage via `org.json`, like `Store.kt`. Settings in SharedPreferences, like `SettingsStore.kt`. No Room, no Drive sync, no CSV. |
| Tests | JUnit 6 (Jupiter) + AssertJ, `org.json` as a test dependency, as in `app/build.gradle.kts` |
| Starting version | `version.txt` = `0.1.0` |

### Files to copy from item-tracker

- `build.gradle.kts`, `settings.gradle.kts` (rootProject.name = “NagMinder”), `gradle.properties`, `gradlew`, `gradlew.bat`, `gradle/wrapper/`.
- `app/build.gradle.kts`: keep the versionName from `version.txt` and the versionCode formula (major × 10,000 + minor × 100 + patch). Drop dependencies the app doesn’t use.
- `.github/workflows/build.yml`: same steps. Rename the APK to `NagMinder-<version>.apk` and the release to `NagMinder <version>`. A push publishes a release only when `version.txt` holds a version not yet tagged.

  > **Changed Dec 24, 2026:** every push also builds the APK, and only `main` publishes. The checkout step is v6 or newer,
  > because this repository uses SHA-256 commit IDs.

- `Updater.kt`: point `LATEST_RELEASE_URL` at `https://api.github.com/repos/mikethecalamity/nagminder/releases/latest` and rename the downloaded file. Keep the launch-time check and the “Update available” dialog from `MainActivity.kt` / `MainViewModel.kt`.
- `ui/Theme.kt` and the `ThemeMode` enum (System default / Light / Dark), including dynamic wallpaper colors on Android 12+ and matching the status-bar icons to the chosen theme.
- `res/xml/file_paths.xml` and the `FileProvider` entry in the manifest (the updater needs them).

### Signing

Generate a **new** `app/release.keystore` for this app, with its own alias and password in `app/build.gradle.kts`. Every build must use that same key so updates install over the previous version and keep the user’s data. The repo is public, so the key is public too; that’s accepted for this personal app.

### README

Write a README like item-tracker’s: how to install from Releases, how versioning works, how to update from inside the app, and a short “How it works” section.

## Build order, testing and acceptance

Ship 0.1.0 with everything below. Push after each step; the workflow must pass (tests green) before the next step starts.

1. **Scaffold:** copy the item-tracker setup with the new names, new keystore, `version.txt` = 0.1.0, an empty Home screen, Settings with theme and updates. Confirm the workflow publishes `NagMinder-0.1.0.apk`.
2. **Model and storage:** Task, Completion and Settings, JSON load and save, pruning, corrupt-file handling.
3. **Planner:** the pure `plan()` function and its unit tests (below).
4. **Engine:** channels, the alarm, the boot and update receiver, the Done receiver, notification posting and clearing.
5. **Screens:** Home, Task editor, Alarm page, the rest of Settings (Reminders, Permissions, Test alerts).
6. **README** and a final version check.

### Unit tests for the planner

Cover at least these cases. Each test builds tasks, completions, settings and a fixed `now`, then checks the returned `Plan`.

- A task due today at 10:00, at 9:59: nothing posted; `nextWake` = 10:00.
- At 10:00: posted with repeat 1; `nextWake` = 11:00.
- At 13:00 (not done): posted with repeat 4.
- Done at 10:30: cleared; no further wakes today.
- Nag off: posted once at 10:00; no repeat scheduled.
- Task time 7:00 with `quietUntil` 9:00: first alert at 9:00.
- Cutoff midnight: the last repeat is before 00:00; the notification is cleared at 00:00 and the occurrence is Missed.
- Cutoff 22:00: no repeat at or after 22:00.
- Task not scheduled today: nothing posted; `nextWake` = its next weekday’s alert time.
- Paused or deleted task: cleared; no wake.
- Phone off from 9:00 to 14:30, task at 10:00: at 14:30, posted right away.
- A daylight-saving change day (America/New\_York, March and November): no skipped or doubled alerts.
- Several tasks: `nextWake` is the earliest; `nextWakeIsAlarm` is true only when an Alarm-style task is due at that time.

Keep item-tracker’s Updater tests (`UpdaterTest.kt`) with the new URL.

The phone checks and open questions are in [TODO.md](../../TODO.md).
