# Reminders

Text from the owner's spec of Dec 20, 2026. A quoted note marks what changed since; where the two differ, the note wins.

## Alert styles

| Style | Sound | Vibration | Pops up on screen | Use for |
| --- | --- | --- | --- | --- |
| Silent | No | No | No (shade only) | Low-priority reminders |
| Vibrate | No | Yes | Yes (heads-up) | Normal tasks |
| Alarm | Alarm sound, looping until touched | Yes | Full-screen when the phone is locked; heads-up when it’s in use | Time-sensitive tasks |

## Nag mode

- With `nag` on, the task notifies at its time, then every `nagIntervalMinutes`, until it is done or the cutoff passes. Default: hourly until midnight.
- Each repeat re-alerts with the task’s style. It replaces the previous notification instead of stacking a new one.
- The notification text shows the count and the start, for example “Reminder 3 · due since 9:00 AM”.
- Swiping the notification away does **not** count as done. The next repeat brings it back.
- With `nag` off, the task notifies once and stays in the shade until done or swiped away.
- At the cutoff, any open notification for the occurrence is removed and the occurrence becomes Missed.

## Quiet hours

One global setting, “Don’t notify before” (`quietUntil`, default 9:00 AM). Nothing alerts between midnight and that time, for any style. Notifications the app owes during that window are sent at `quietUntil`.

> **Changed Dec 26, 2026 (0.3.0), by the owner:** alarms ignore quiet hours and ring at their set time. Do Not Disturb
> still silences them.
>
> **Changed Dec 26, 2026 (0.3.1), by the owner:** repeats can run past midnight until "Stop for the day at", so quiet
> hours last from that time until `quietUntil`.

## Marking done

- **From the notification:** every notification has a **Done** action button. Tapping it records the completion, removes the notification and cancels further repeats for that occurrence, without opening the app. It must work from the lock screen and from the expanded notification shade on a Pixel.
- **From the alarm screen:** the full-screen Alarm page has **Done** and **Not now**. Not now silences it and closes the page; the next repeat still comes.
  > **Changed Dec 24, 2026 (0.2.0):** the second button is now **Snooze**. The page also shows the group's name.
- **In the app:** a checkbox on each of today’s tasks. Unchecking it undoes the completion; if the occurrence is still before the cutoff, nagging resumes at the next interval.
- Tapping the notification body opens the app on the Today list.

## Snooze

> **Added Dec 24, 2026 (0.2.0), by the owner.**

- Snooze silences one task for one repeat interval, then it alerts again. After that, repeats follow the usual schedule.
- It also works for a task that notifies only once.
- Saving the task ends its snooze. A snooze ends at the cutoff at the latest, and Home then says "Snoozed until its next day".
- Only a task that is reminding now can be snoozed, so an alarm page left open overnight can't delay the next alert.
- A task still not done at the cutoff counts as missed, snoozed or not. It starts again at its usual time on its next
  chosen day: a Monday to Thursday task missed on Monday comes back on Tuesday.

> **Changed Dec 26, 2026 (0.3.0), by the owner:** Snooze had its own length in Settings (30 minutes by default). It now
> uses "Repeat every". The owner also confirmed that a missed task waits for its next chosen day.

## Do Not Disturb

> **Added Dec 24, 2026 (0.2.0), by the owner:** reminders respect Do Not Disturb.

- While it is on, an Alarm is posted silently and without the full-screen page. Android silences the other styles itself.
- When it ends, an alarm rings at its next repeat. A task that notifies only once does not ring later.

## Notification and scheduling engine

This is the core of the app and must be reliable: an alert that doesn’t fire is the one failure that matters. Subscription Tracker’s `Reminders.kt` deliberately used one inexact daily alarm and no boot receiver. **Do not copy that approach here.** NagMinder needs exact alarms and must reschedule after a restart.

### One planner, one alarm

Keep all timing logic in one pure Kotlin function with no Android imports, so it can be unit tested:

```
fun plan(tasks: List<Task>, completions: List<Completion>, settings: Settings, now: LocalDateTime): Plan

data class Plan(
    val postNow: List<Due>,        // occurrences to notify right now (task + repeat count)
    val clearNow: List<String>,    // task ids whose notifications must be removed (done, cutoff passed, paused, deleted)
    val nextWake: LocalDateTime?,  // the earliest future time anything is owed; null if nothing is scheduled
    val nextWakeIsAlarm: Boolean,  // true if an ALARM-style task is due at nextWake
)
```

> **Changed Dec 24, 2026 (0.1.0), while building:** `plan()` takes `now` as a `ZonedDateTime`, because a `LocalDateTime` can't tell
> apart the two 1:30 AMs when the clocks go back. It also takes `alertedAt`, so a reminder that already sounded doesn't sound
> again each time the app is opened. Since 0.2.0 it takes `snoozedUntil` too.

The app keeps a single alarm with AlarmManager, set to `nextWake`. Run the planner, post or clear notifications, and set the alarm again on each of these events:

1. The alarm fires.
2. A task is added, edited, paused or deleted, or a setting changes.
3. A task is marked done or undone (in the app or from a notification).
4. The app is opened.
5. The phone restarts, the app is updated, or the time or time zone changes.

Because every run recomputes from the saved data, a missed or duplicate alarm fixes itself on the next run. When the phone was off at a task’s time, the planner posts it as soon as it runs, unless quiet hours or the cutoff say otherwise.

### Timing rules

- First alert of the day = max(task `time`, `quietUntil`). For an Alarm, just `time`, since 0.3.0.
- Repeats come every `nagIntervalMinutes` after the first alert, while the occurrence is not done and before the cutoff. A cutoff of 00:00 means the end of that day.
- A cutoff before noon is on the next day, since 0.3.1. With a cutoff of 1:00 AM, Monday's reminders run until 1:00 AM on
  Tuesday and still belong to Monday: Done at 12:30 AM completes Monday. If the task starts again before the cutoff, the
  new day takes over at that moment.
- At the cutoff, clear the notification.
- Do the arithmetic in the phone’s time zone with `ZonedDateTime`, so daylight-saving days don’t shift or double an alert.

> **Changed Dec 24, 2026 (0.1.0), while building:** repeats are counted in elapsed time, so they stay one interval apart on
> daylight-saving days.

### Alarms and permissions

| Need | How |
| --- | --- |
| Exact timing | `USE_EXACT_ALARM` permission (granted automatically; fine for a sideloaded reminder app), plus `SCHEDULE_EXACT_ALARM` with `android:maxSdkVersion="32"` for Android 12. Still check `canScheduleExactAlarms()` and fall back to `setAndAllowWhileIdle` if it returns false. |
| Alarm type | `setAlarmClock` when `nextWakeIsAlarm` (most reliable in Doze, shows the alarm icon); otherwise `setExactAndAllowWhileIdle(RTC_WAKEUP, …)`. |
| Notifications | `POST_NOTIFICATIONS`, requested at first launch on Android 13+. |
| Full-screen alarm page | `USE_FULL_SCREEN_INTENT`. On Android 14+ check `NotificationManager.canUseFullScreenIntent()`; if false, the Alarm style still sounds and shows heads-up, and Settings shows a fix-it link to `ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT`. |
| Restarts and updates | `RECEIVE_BOOT_COMPLETED`; one receiver for `BOOT_COMPLETED`, `MY_PACKAGE_REPLACED`, `TIME_SET` and `TIMEZONE_CHANGED` that runs the planner. |

> **Changed Dec 24, 2026 (0.1.0), while building:** the restart, update and clock-change receiver (`SystemEventReceiver`) is
> separate from the one for the alarm and the notification buttons (`AlertReceiver`).

### Notification channels

Create three channels at startup. Android fixes a channel’s sound and importance after creation, so put a version suffix in each ID (`silent_v1`, `vibrate_v1`, `alarm_v1`) and create a new ID if a channel’s behavior must change.

| Channel | Importance | Sound | Vibration | Extra |
| --- | --- | --- | --- | --- |
| Silent | `IMPORTANCE_LOW` | none | off | — |
| Vibrate | `IMPORTANCE_HIGH` | none | on | heads-up |
| Alarm | `IMPORTANCE_HIGH` | default alarm tone, `AudioAttributes.USAGE_ALARM` | on | `CATEGORY_ALARM`, `FLAG_INSISTENT` (loops until touched), full-screen intent to the alarm page |

The alarm tone plays at alarm volume and follows the phone’s Do Not Disturb rule for alarms, which allows them by default.

> **Changed Dec 24, 2026 (0.2.0), by the owner:** Do Not Disturb silences alarms too. See [Do Not Disturb](#do-not-disturb).

### Each notification

- One notification per task, with an ID derived from the task id, so a repeat replaces the earlier one. Re-post it with `setOnlyAlertOnce(false)` so it sounds or vibrates again. If the Pixel doesn’t re-alert on an update, cancel and re-post instead.
- Title = task name. Text = notes if set, plus “Reminder N · due since 9:00 AM”.
- Action **Done**: a `PendingIntent.getBroadcast` (immutable, request code unique per task) to a non-exported receiver. The receiver uses `goAsync()`, saves the completion, cancels the notification and reruns the planner.
- Tap: opens `MainActivity` on Today.
- Visibility public, so the Done button works on the lock screen.

> **Changed Dec 24, 2026 (0.1.0), while building:** the task id is the notification's tag, so no two tasks can share one. The old
> notification is always cancelled before a repeat is posted, because Android opens the full-screen page only for a new one.
> Tapping an alarm's notification removes it, or its sound would keep looping behind the app.
>
> **Changed Dec 24, 2026 (0.2.0), by the owner:** the title is "Group: task" for a task in a group, and there is a **Snooze** action
> next to **Done**.
