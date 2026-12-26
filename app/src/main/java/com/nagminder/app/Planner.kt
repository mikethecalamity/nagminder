package com.nagminder.app

import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * One task on one date it is due
 *
 * @property firstAt the first alert, after quiet hours are applied
 * @property cutoffAt when repeating stops and the task counts as missed
 */
data class Occurrence(val task: Task, val date: LocalDate, val firstAt: ZonedDateTime, val cutoffAt: ZonedDateTime)

/** Where an [Occurrence] stands at some moment */
sealed interface OccurrenceState {
    data object Upcoming : OccurrenceState

    /**
     * @property count the current reminder, starting at 1
     * @property since when the current reminder came due
     */
    data class Nagging(val count: Int, val since: ZonedDateTime) : OccurrenceState
    data class Done(val at: LocalDateTime) : OccurrenceState
    data object Missed : OccurrenceState
}

/** A reminder to post */
data class Due(val task: Task, val date: LocalDate, val count: Int, val firstAt: ZonedDateTime)

/**
 * What the app owes right now and when to look again
 *
 * @property postNow reminders to alert for now
 * @property clearNow ids of tasks that must not have a notification: done, snoozed, paused, deleted or not due now
 * @property nextWake the earliest future time anything is owed, or null when nothing is scheduled
 * @property nextWakeIsAlarm whether an Alarm-style reminder is due at [nextWake]
 */
data class Plan(
    val postNow: List<Due>,
    val clearNow: List<String>,
    val nextWake: ZonedDateTime?,
    val nextWakeIsAlarm: Boolean,
)

/** The longest snooze; anything further ahead means the clock was moved back */
private val MAX_SNOOZE: Duration = Duration.ofMinutes(NAG_INTERVALS.max().toLong())

private data class Wake(val at: ZonedDateTime, val isAlarm: Boolean)

/**
 * Decide what to post, what to clear and when to wake up next
 *
 * This runs on every change and app open, not just when a reminder is due, so [alertedAt] keeps a reminder that has
 * already sounded from sounding again.
 *
 * @param tasks all tasks, with the dates they really run
 * @param completions the recorded completions
 * @param settings the user's [Settings]
 * @param now the current time in the phone's time zone
 * @param alertedAt when each task with a live reminder last alerted, by task id
 * @param snoozedUntil when each snoozed task may alert again, by task id
 * @return the [Plan]
 */
fun plan(
    tasks: List<Task>,
    completions: List<Completion>,
    settings: Settings,
    now: ZonedDateTime,
    alertedAt: Map<String, Instant> = emptyMap(),
    snoozedUntil: Map<String, Instant> = emptyMap(),
): Plan {
    val snoozed = snoozedUntil.filterValues { until -> until.isSnoozeAt(now) }
    val today = now.toLocalDate()
    val nagging = tasks.mapNotNull { task ->
        if (task.id in snoozed) return@mapNotNull null
        currentOccurrences(task, settings, now).firstNotNullOfOrNull { occurrence ->
            (occurrence.state(completions, settings, now) as? OccurrenceState.Nagging)?.let { state ->
                Due(task, occurrence.date, state.count, occurrence.firstAt) to state.since
            }
        }
    }
    val postNow = nagging.filter { (due, since) ->
        val alerted = alertedAt[due.task.id]
        // An alert time in the future means the clock was moved back, so it says nothing about this reminder
        alerted == null || alerted < since.toInstant() || alerted > now.toInstant()
    }
    val wakes = tasks.flatMap { task ->
        val from = maxOf(today, task.window.start ?: today)
        // Seven days ahead is the same weekday again, for a task whose turn today is over
        val ahead = (0L..7L).mapNotNull { days -> occurrence(task, from.plusDays(days), settings, now.zone) }
        (currentOccurrences(task, settings, now) + ahead).mapNotNull { occurrence ->
            occurrence.nextWake(completions, settings, now, snoozed[task.id])
        }
    }
    val nextWake = wakes.minOfOrNull(Wake::at)
    return Plan(
        postNow = postNow.map { (due, _) -> due },
        clearNow = (tasks.map(Task::id) + alertedAt.keys).distinct() - nagging.map { (due, _) -> due.task.id }.toSet(),
        nextWake = nextWake,
        nextWakeIsAlarm = wakes.any { wake -> wake.at == nextWake && wake.isAlarm },
    )
}

/**
 * Decide when a snooze that starts now ends: one repeat interval later, or at the cutoff if that comes first
 *
 * Only a task that is reminding now can be snoozed. An alarm page left open overnight would otherwise delay the
 * task's next alert.
 *
 * @param task the [Task], with the dates it really runs
 * @param completions the recorded completions
 * @param settings the user's [Settings]
 * @param now the current time
 * @return the end of the snooze, or null when there is nothing to snooze
 */
fun snoozeEnd(task: Task, completions: List<Completion>, settings: Settings, now: ZonedDateTime): ZonedDateTime? {
    val occurrence = currentOccurrences(task, settings, now)
        .firstOrNull { occurrence -> occurrence.state(completions, settings, now) is OccurrenceState.Nagging }
        ?: return null
    return minOf(now.plusMinutes(settings.nagIntervalMinutes.toLong()), occurrence.cutoffAt)
}

/** Check whether a snooze that lasts until this time is still running */
fun Instant.isSnoozeAt(now: ZonedDateTime): Boolean =
    isAfter(now.toInstant()) && !isAfter(now.toInstant().plus(MAX_SNOOZE))

/** Check whether a task is active and scheduled on a date */
fun Task.isDueOn(date: LocalDate): Boolean = enabled && date.dayOfWeek in days && date in window

/** Check whether a task's dates still hold any of its days, from a date on */
fun Task.hasDaysLeft(from: LocalDate): Boolean {
    val first = maxOf(from, window.start ?: from)
    return (0L..6L).any { days -> isDueOn(first.plusDays(days)) }
}

/**
 * Find a task's occurrence on a date
 *
 * @param task the [Task]
 * @param date the date to check
 * @param settings the user's [Settings]
 * @param zone the phone's time zone
 * @return the occurrence, or null when the task is paused or not due that day
 */
fun occurrence(task: Task, date: LocalDate, settings: Settings, zone: ZoneId): Occurrence? {
    if (!task.isDueOn(date)) return null
    val firstTime = if (task.alertStyle == AlertStyle.ALARM) task.time else maxOf(task.time, settings.quietUntil)
    val firstAt = date.atTime(firstTime).atZone(zone)
    val cutoffDate = if (settings.cutoff.isNextDayCutoff()) date.plusDays(1) else date
    val cutoffAt = cutoffDate.atTime(settings.cutoff).atZone(zone)
    // The task's next day takes over when it starts, so one task never reminds for two days at once
    val nextAt = date.plusDays(1).takeIf(task::isDueOn)?.atTime(firstTime)?.atZone(zone)
    return Occurrence(task, date, firstAt, if (nextAt != null) minOf(cutoffAt, nextAt) else cutoffAt)
}

/**
 * Find the occurrences that matter right now: today's, and yesterday's while it runs past midnight
 *
 * @param task the [Task], with the dates it really runs
 * @param settings the user's [Settings]
 * @param now the current time
 * @return the occurrences, yesterday's first
 */
fun currentOccurrences(task: Task, settings: Settings, now: ZonedDateTime): List<Occurrence> {
    val today = now.toLocalDate()
    val yesterday = occurrence(task, today.minusDays(1), settings, now.zone)?.takeIf { occurrence ->
        // A task added after midnight does not start with a reminder for the day before
        now.isBefore(occurrence.cutoffAt) && !task.createdAt.toLocalDate().isAfter(occurrence.date)
    }
    return listOfNotNull(yesterday, occurrence(task, today, settings, now.zone))
}

/**
 * Work out where an occurrence stands
 *
 * @param completions the recorded completions
 * @param settings the user's [Settings]
 * @param now the current time
 * @return the state
 */
fun Occurrence.state(completions: List<Completion>, settings: Settings, now: ZonedDateTime): OccurrenceState {
    val completion = completions.firstOrNull { completion -> completion.taskId == task.id && completion.date == date }
    return when {
        completion != null -> OccurrenceState.Done(completion.completedAt)
        !now.isBefore(cutoffAt) -> OccurrenceState.Missed
        now.isBefore(firstAt) -> OccurrenceState.Upcoming
        !task.nag -> OccurrenceState.Nagging(1, firstAt)
        else -> {
            // Elapsed time, not clock time, so a daylight-saving change neither skips nor doubles a reminder
            val repeats = Duration.between(firstAt, now).toMinutes() / settings.nagIntervalMinutes
            OccurrenceState.Nagging(repeats.toInt() + 1, firstAt.plusMinutes(repeats * settings.nagIntervalMinutes))
        }
    }
}

private fun Occurrence.nextWake(
    completions: List<Completion>,
    settings: Settings,
    now: ZonedDateTime,
    snoozedUntil: Instant?,
): Wake? {
    val nextAlert = when (val state = state(completions, settings, now)) {
        is OccurrenceState.Done, OccurrenceState.Missed -> return null
        OccurrenceState.Upcoming -> firstAt
        is OccurrenceState.Nagging -> when {
            snoozedUntil != null -> snoozedUntil.atZone(now.zone)
            task.nag -> state.since.plusMinutes(settings.nagIntervalMinutes.toLong())
            else -> cutoffAt
        }
    }
    // Past the last reminder there is still one wake, to clear the notification at the cutoff
    return if (nextAlert.isBefore(cutoffAt)) Wake(nextAlert, task.alertStyle == AlertStyle.ALARM)
    else Wake(cutoffAt, isAlarm = false)
}

/**
 * List the tasks that were due on a date and not done before the cutoff
 *
 * shortcut: judged by each task's current days, dates and pause state, so a task edited since then can be listed
 * wrongly; upgrade by storing missed occurrences if that matters
 *
 * @param data the saved data
 * @param date a past date
 * @param settings the user's [Settings]
 * @param now the current time
 * @return the missed tasks
 */
fun missedOn(data: AppData, date: LocalDate, settings: Settings, now: ZonedDateTime): List<Task> =
    data.scheduledTasks.filter { task ->
        !task.createdAt.toLocalDate().isAfter(date) &&
            occurrence(task, date, settings, now.zone)?.state(data.completions, settings, now) == OccurrenceState.Missed
    }

/** Check whether a cutoff falls on the day after the task's day: any time before noon, midnight included */
fun LocalTime.isNextDayCutoff(): Boolean = this < LocalTime.NOON

/** Check that a time of day comes before the cutoff */
fun LocalTime.isBeforeCutoff(cutoff: LocalTime): Boolean = cutoff.isNextDayCutoff() || this < cutoff

/**
 * Explain why settings would stop a reminder from ever firing
 *
 * @param settings the [Settings] to check
 * @param tasks all tasks
 * @return the reason, or null when the settings work
 */
fun settingsProblem(settings: Settings, tasks: List<Task>): String? {
    val tooLate = tasks.firstOrNull { task -> task.enabled && !task.time.isBeforeCutoff(settings.cutoff) }
    return when {
        !settings.quietUntil.isBeforeCutoff(settings.cutoff) ->
            "\"Don't notify before\" must be earlier than \"Stop for the day at\""
        tooLate != null -> "\"${tooLate.name}\" is due at ${tooLate.time.label()}, after that. Change its time first."
        else -> null
    }
}
