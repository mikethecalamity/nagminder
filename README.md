# NagMinder

A personal Android to-do app for tasks that repeat on set days of the week. It keeps reminding you until a task is
marked done.

## Install

On your phone, open this repository → **Releases** → tap `NagMinder-<version>.apk` → **Install**. Android asks you to
allow installing from your browser the first time.

On first launch, allow notifications. Then open **Settings → Permissions** and check that every row says *Allowed*.
**Test alerts** on the same screen shows what each alert style does on your phone.

## Update

The app checks for a newer release each time it's freshly opened and offers to update. You can also use
**Settings → Check for updates → Update to x.y.z**. The first time, Android asks you to allow NagMinder to install apps.
This needs the repository to stay public, since the app reads the latest release without signing in to GitHub.

## Versions and releases

Every push runs the **Build APK** workflow (`.github/workflows/build.yml`), which runs the tests and builds the APK.
A push to `main` also publishes `NagMinder-<version>.apk` when `version.txt` holds a version that has not been released
yet, so bump it for every release: patch for fixes, minor for features. Android's internal versionCode is derived from
it (0.2.0 → 200).

Builds are signed with `app/release.keystore`, so each one installs over the last and keeps your data. The key is
public along with the repository, so install updates only from this repository's Releases.

## Build it yourself

Open the folder in a current Android Studio (the build uses Gradle 9.1 and Android Gradle Plugin 9.0), or run
`./gradlew assembleRelease` with the Android SDK installed. Run the tests with `./gradlew test`.

## How it works

- **Tasks** repeat weekly on the days you choose. Each has a time and an alert style: *Silent* (shade only),
  *Vibrate* (pops up), or *Alarm* (loops the alarm sound, and fills the screen when the phone is locked).
- **Keep reminding until done** repeats the alert at the interval in Settings (every hour by default) until you mark the
  task done or reach "Stop for the day at" (midnight by default, or as late as the next morning). A task not done by
  then is missed and starts again on its next chosen day.
- **Groups** hold tasks that belong together, such as a league. A group's start and end dates apply to all its tasks, so
  a season is set in one place, and its name is on every reminder. A task without a group can have its own dates.
- **Done** is on every notification, including on the lock screen, and as a checkbox in the app. Swiping a notification
  away doesn't mark the task done; if it keeps reminding, the next repeat brings it back.
- **Snooze** silences a task for one repeat interval, then it reminds you again.
- **Do Not Disturb** silences every style, including Alarm. Reminders still arrive in the shade, and an alarm that keeps
  reminding rings again at its next repeat after Do Not Disturb ends.
- **Quiet hours:** only alarms ring between "Stop for the day at" and "Don't notify before" (9:00 AM by default).
  Everything else waits until then.

More detail: [SPEC.md](SPEC.md) says what the app does and where each topic is written down.
