# To do

## Acceptance on a real Pixel

The build passing is not enough. The owner checks these on the phone before calling 0.1.0 done:

- [ ] Installs from the Releases APK; Settings → Check for updates finds and installs a newer build without losing data.
- [ ] Theme switches between System, Light and Dark, and the status bar follows.
- [ ] Each Test alert button produces the right behavior: silent in the shade, vibrate with heads-up, alarm with a looping sound and a full-screen page when locked.
- [ ] Done in the notification shade (expanded) marks the task done without opening the app; no more repeats come that day.
- [ ] Done works from the lock screen.
- [ ] A nagging task repeats on the interval and stops at the cutoff.
- [ ] Nothing alerts before the “Don’t notify before” time.
- [ ] After restarting the phone and unlocking it, due reminders still arrive.
- [ ] Swiping a nag away doesn’t mark it done; it comes back at the next repeat.

- [ ] A group can be created with a name and dates. This was never tested: the simulator can't type into a dialog.
- [ ] Snooze on a real task silences it, and Home shows "Snoozed until…".
- [ ] A test alarm during Do Not Disturb makes no sound.

## Open questions for the owner

- Should Alarm-style tasks ignore quiet hours? This spec applies quiet hours to every style.
- Should a missed task carry over to the next day? This spec drops it at the cutoff and shows it once under “Missed yesterday”.
