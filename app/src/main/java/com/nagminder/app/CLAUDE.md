# Rules for the app code

- `Planner.kt`, `Model.kt` and `Store.kt` have no Android imports, so plain unit tests can cover them. Timing rules go in
  `Planner.kt`, with a test in `PlannerTest.kt`.
- Change saved data only through `Engine.kt`. It saves and replans one change at a time; a write from elsewhere can lose
  data or leave the alarm wrong.
- A new saved field must be optional when `Store.kt` reads it. A missing required field makes an update treat existing
  tasks as a corrupt file and start empty. Test it with JSON that lacks the field, as `loadTestSavedBeforeGroups` does.
- Android never changes a notification channel's sound or importance after creating it. To change either, give the channel
  a new ID in `Notifier.kt` (`alarm_v1` → `alarm_v2`).
- `ui/TaskEditor.kt` rebuilds the whole task when saving. Carry every new `Task` field over there, or editing a task erases
  it.
