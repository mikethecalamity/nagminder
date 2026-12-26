# Screens

Text from the owner's spec of Dec 20, 2026. A quoted note marks what changed since; where the two differ, the note wins.

## Screens and UX

The app has four screens. Each uses Material 3 and follows the chosen theme.

### 1. Home

- Top bar: “NagMinder” and a settings gear.
- **Today** section: today’s enabled tasks, sorted by first alert time. Each row shows a checkbox, the name, the time, a small alert-style icon (bell-off, vibrate or alarm clock) and a state label: Upcoming, Reminding (with the count), Done at 10:42 AM, or Missed.
- **Missed yesterday** line, only when something was missed yesterday. Tapping it lists those tasks. It’s informational; nothing carries over.
- **All tasks** section: every task, sorted by name. Each row shows the name, day chips (M T W T F S S, with active days filled), the time and the style icon. Paused tasks are dimmed and labeled “Paused”.
- Tap a row to edit it. A round floating **+** button at the bottom center adds a task.
- Empty state: one line explaining what to do, such as “Add a task to get reminded on certain days”.

> **Changed Dec 24, 2026 (0.2.0), while building:** each group is its own section, with its dates and its tasks in weekday order. Tap
> the group's heading to edit it. Tasks with no group come last, under "Other tasks". A snoozed task shows "Snoozed until
> 10:45 AM", and a task whose dates are over is dimmed and labeled "Ended".
>
> **Changed Dec 26, 2026, by the owner:** the screens were polished without changing what they do. On Home, only a task
> reminding now is in the accent color, as "Reminder 3"; snoozed, upcoming and done tasks are quiet. The day chips are a
> gray strip with today circled, and the editor uses the same strip to pick days. A task past its last day says "Ended
> Dec 21, 2026", or "No days left in its dates" when only days it doesn't use remain. At the default interval, the
> editor says "Every hour until midnight".

### 2. Task editor (add and edit)

1. Name (required; Save stays disabled while it’s blank).
2. Notes (optional).
3. Days: seven toggle chips, Monday first. At least one must be on.
4. Time: a time picker, defaulting to the quiet-hours end.
5. Alert style: a three-way segmented button (Silent, Vibrate, Alarm), with a one-line description of the selected style.
6. “Keep reminding until done” switch (nag), on by default, with “Every 1 hour until 12:00 AM” from the current settings as its description.
7. “Active” switch (pause or resume).
8. When editing: a Delete button that asks for confirmation first.

> **Changed Dec 24, 2026 (0.2.0), while building:** **Group** and **Dates** come after Days. A group can be created from here.

Show inline notes for the time rules from Features (before quiet hours, after cutoff). If today is one of the chosen days and the time has passed, saving starts the reminders today. Show a line saying so.

### 3. Alarm page (full screen)

Shown over the lock screen for Alarm-style tasks (`showWhenLocked`, `turnScreenOn`). Large task name, notes, the due time and the repeat count. Two big buttons: **Done** and **Not now**. Opening the page doesn’t stop the sound by itself; either button does. Its activity is non-exported, excluded from recents and `singleInstance`.

> **Changed Dec 24, 2026 (0.2.0), while building:** the buttons are **Done** and **Snooze**, and the group's name is above the task name.
>
> **Changed Dec 26, 2026, by the owner:** the time the task came due is the largest text, under "Reminder 3 · due since".

### 4. Settings

See the Settings screen section.

## Settings screen

Build it like item-tracker’s `ui/SettingsScreen.kt`: a scrolling column of `Card` sections, each with a title, rows with a label and a one-line description, and the version and update button at the bottom. Reuse its `Section`, `SwitchSetting` and radio-row patterns.

| Section | Setting | Control | Default |
| --- | --- | --- | --- |
| Reminders | Don’t notify before | Time picker | 9:00 AM |
| Reminders | Repeat every | Choice of 15 min, 30 min, 1 hour, 2 hours | 1 hour |
| Reminders | Stop repeating at | Time picker; 12:00 AM means end of day | 12:00 AM |
| Reminders | Test alerts | Three buttons: Test silent, Test vibrate, Test alarm. Each posts a sample notification with a working Done button 5 seconds later. | — |
| Permissions | Notifications, Exact alarms, Full-screen alarms | One row each, showing Allowed or Off. When Off, a button opens the matching Android settings page. Hide a row on Android versions where it doesn’t apply. | — |
| Appearance | Theme | Radio rows: System default, Light, Dark | System default |
| (bottom) | Version and updates | “Version x.y.z” and the Check for updates / Update to x.y.z button, copied from `UpdateSection` | — |

- Changing any Reminders setting reruns the planner right away.
- Keep the check for updates on each fresh launch, with the “Update available … Update now / Later” dialog, exactly as item-tracker does.
- Add a “Notification sounds and channels” link that opens Android’s notification settings for the app (`ACTION_APP_NOTIFICATION_SETTINGS`), where the user can change each channel’s tone.

> **Changed Dec 24, 2026 (0.1.0), while building:** a time setting that would stop a task from ever alerting is refused, and the
> message names the task.
>
> **Changed Dec 24, 2026 (0.2.0), while building:** Reminders also has "Snooze for": 15 min, 30 min, 1 hour or 2 hours, default 30 min.
>
> **Changed Dec 26, 2026, by the owner:** "Repeat every" and "Snooze for" are each one row of four choices, and the three
> test buttons share a row.
>
> **Changed Dec 26, 2026, by the owner:** "Stop repeating at" is now "Stop for the day at", because the old name was
> unclear. 12:00 AM shows as "Midnight" there, and as "midnight" in the editor.
>
> **Changed Dec 26, 2026 (0.3.0), by the owner:** "Snooze for" is gone; Snooze uses "Repeat every". The editor's quiet-hours
> note doesn't show for alarms.
>
> **Changed Dec 26, 2026 (0.3.1), by the owner:** "Stop for the day at" can be after midnight. Any time before noon is on
> the next day. Until then, Home lists the day before's tasks first, marked "Yesterday".
