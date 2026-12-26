# Tasks, groups and saved data

Text from the owner's spec of Dec 20, 2026. A quoted note marks what changed since; where the two differ, the note wins.

## Repeating tasks

- A task repeats every week on its chosen weekdays, at its chosen time.
- If the chosen time falls before `quietUntil`, the first notification waits until `quietUntil`. The task editor shows a one-line note when this happens.
- If the time is after the cutoff, the editor refuses to save and says why.

## Groups and dates

> **Added Dec 24, 2026 (0.2.0), by the owner**, to run reminders only within a window of dates and to group tasks, for
> example by league.

- A group has a name and an optional first and last day, both included.
- A task in a group follows the group's dates. A task with no group can have its own.
- Deleting a group keeps its tasks. They take over its dates, so a finished season doesn't start up again.

## Data model

There are three kinds of record: tasks, completions and settings. A task due on a given date is an **occurrence**, identified by (task id, date). Occurrences are computed, never stored; only their completions are saved.

### Task

| Field | Type | Default | Notes |
| --- | --- | --- | --- |
| `id` | String (UUID) | new UUID | Stable; also used to derive the notification ID |
| `name` | String | required | Shown as the notification title. Not blank. |
| `notes` | String? | null | Optional; shown as the notification text when set |
| `days` | Set\<DayOfWeek> | required | At least one day |
| `time` | LocalTime | the quiet-hours end (9:00 AM) | First notification of the day |
| `alertStyle` | `SILENT` \| `VIBRATE` \| `ALARM` | `VIBRATE` | See Notification and scheduling engine |
| `nag` | Boolean | true | true = repeat until done or cutoff; false = notify once |
| `enabled` | Boolean | true | Paused tasks send nothing and aren’t listed under Today |
| `createdAt` | LocalDateTime | now | For sorting and debugging |

### Completion

| Field | Type | Notes |
| --- | --- | --- |
| `taskId` | String | The task it belongs to |
| `date` | LocalDate | The occurrence’s date |
| `completedAt` | LocalDateTime | When it was marked done |

Unchecking a done occurrence in the app deletes its completion. Keep completions for 90 days, then prune them on app start. Deleting a task deletes its completions.

### Occurrence state (computed)

| State | Rule |
| --- | --- |
| Upcoming | Due today, not done, before its first notification time |
| Nagging | Due today, not done, between first notification time and cutoff |
| Done | A completion exists for (task, date) |
| Missed | Due on that date, not done, and the cutoff has passed |

### Settings

| Field | Type | Default |
| --- | --- | --- |
| `themeMode` | `SYSTEM` \| `LIGHT` \| `DARK` | `SYSTEM` |
| `quietUntil` | LocalTime | 9:00 AM (no task starts before this, except alarms since 0.3.0) |
| `nagIntervalMinutes` | Int, one of 15, 30, 60, 120 | 60 |
| `cutoff` | LocalTime | 00:00 = end of day (midnight) |

Store tasks and completions together in one `data.json`, written atomically (write a temp file, then rename). Keep a parse-safe loader: a corrupt file must not crash the app. Rename it to `data.corrupt-<timestamp>.json` and start empty.

> **Changed Dec 24, 2026 (0.2.0):** `Task` also has `window` (first and last day, both optional) and `groupId` (optional).
> `Group` is a fourth kind of record: `id`, `name`, `window`. `data.json` holds groups too.
>
> `Missed` is worked out from a task's current days, dates and pause state, so a task edited since then can be listed
> wrongly.
>
> **Changed Dec 26, 2026 (0.3.1), by the owner:** `cutoff` can be after midnight, so an occurrence can still be reminding on
> the next date. See [Timing rules](reminders.md#timing-rules).
