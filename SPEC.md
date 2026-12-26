# NagMinder: what the app does

Text from the owner's spec of Dec 20, 2026. A quoted note marks what changed since; where the two differ, the note wins.

## Where each topic lives

| Topic | File |
| --- | --- |
| Tasks, groups, dates, saved data | [docs/spec/tasks.md](docs/spec/tasks.md) |
| Alert styles, repeats, snooze, quiet hours, Do Not Disturb, timing, notifications | [docs/spec/reminders.md](docs/spec/reminders.md) |
| Home, task editor, alarm page, settings | [docs/spec/screens.md](docs/spec/screens.md) |
| Tools, signing, versions, updater, build order, tests | [docs/spec/build-and-release.md](docs/spec/build-and-release.md) |
| Phone checks | [TODO.md](TODO.md) |

## Overview

NagMinder is a personal, sideloaded Android to-do app for tasks that repeat on set days of the week. It keeps notifying until a task is marked done, so recurring chores on different weekdays don’t slip.

- **Platform:** Android only, tested on a Google Pixel. Installed from GitHub Releases, not the Play Store.
- **Repo:** `mikethecalamity/nagminder` (create it before starting).
- **Template:** copy the setup of `mikethecalamity/item-tracker` (the Subscription Tracker app). Reuse its build files, release workflow, in-app updater, theme handling and settings screen patterns.
- **Core promise:** a task due today keeps alerting, at the style chosen for it, until it is marked done or the day’s cutoff passes.

What the user asked for:

1. Tasks repeat on chosen days of the week.
2. Each task has its own alert style: silent, vibrate, or full alarm for time-sensitive ones.
3. Constant (nag) mode re-notifies every hour until midnight, or until the task is done.
4. A task can be marked done from the Pixel notification shade.
5. The task’s name shows in its notification.
6. A global quiet-hours setting: no notifications before a set time of day.
7. Light, dark and system themes, a settings screen, and in-app update checks, as in Subscription Tracker.

> **Changed Dec 24, 2026 (0.2.0), by the owner:** groups with dates, dates on single tasks and Snooze were added, the group name leads each
> notification title, and Do Not Disturb silences every style.

## Not in version 1

One-time (non-repeating) tasks, snooze for a chosen time, per-task nag intervals, task groups or tags, every-other-week schedules, cloud sync and backup. Add them only when asked.

> **Changed Dec 24, 2026 (0.2.0), by the owner:** task groups and snooze are now in the app.
>
> **Changed Dec 26, 2026 (0.3.0), by the owner:** Snooze lasts one repeat interval.
>
> **Decided Dec 26, 2026, by the owner:** Android's own backup (`allowBackup` in the manifest) stays on, because it can restore
> tasks on a new phone. The app itself still has no sync or backup.

## How the code fits together

Paths are under `app/src/main/java/com/nagminder/app/`.

- `Planner.kt` holds all the timing rules in one pure function, `plan()`: what to post, what to clear, and when to wake
  up next. The unit tests cover it, including daylight-saving days.
- `Engine.kt` owns the saved data. It saves each change, runs the planner, and sets one exact alarm for the next wake.
  It runs again when the alarm fires, the app opens, the phone restarts, the app updates or the clock changes, so a
  missed alarm corrects itself on the next run.
- Tasks, groups and completions are in `data.json` in the app's private storage. A file that can't be read is kept as
  `data.corrupt-<timestamp>.json` and the app starts empty.
