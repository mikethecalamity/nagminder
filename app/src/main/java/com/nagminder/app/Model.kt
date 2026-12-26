package com.nagminder.app

import java.io.Serializable
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.UUID

/** How a task gets attention */
enum class AlertStyle(val label: String, val description: String) {
    SILENT("Silent", "Shows in the notification shade only. No sound or vibration."),
    VIBRATE("Vibrate", "Vibrates and pops up on screen"),
    ALARM("Alarm", "Plays the alarm sound until you respond, and fills the screen when the phone is locked. " +
        "Rings during quiet hours, but not during Do Not Disturb."),
}

/** Color theme choices */
enum class ThemeMode(val label: String) {
    SYSTEM("System default"),
    LIGHT("Light"),
    DARK("Dark"),
}

/**
 * Limit reminders to a range of dates, both ends included
 *
 * @property start the first day, or null for no limit
 * @property end the last day, or null for no limit
 */
data class DateWindow(val start: LocalDate? = null, val end: LocalDate? = null) : Serializable {
    operator fun contains(date: LocalDate): Boolean =
        (start == null || !date.isBefore(start)) && (end == null || !date.isAfter(end))
}

/** A set of tasks that share a season, such as a league; its dates apply to all of them */
data class Group(val id: String = UUID.randomUUID().toString(), val name: String, val window: DateWindow = DateWindow())

/**
 * Hold a task that repeats every week on its chosen days
 *
 * @property time first notification of the day, unless quiet hours push it later, which they never do to an alarm
 * @property nag true to repeat until done or the cutoff, false to notify once
 * @property window the dates the task runs; a task in a group follows the group's dates instead
 * @property groupId the [Group] it belongs to, or null
 * @property enabled false while the task is paused
 */
data class Task(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val notes: String? = null,
    val days: Set<DayOfWeek>,
    val time: LocalTime,
    val alertStyle: AlertStyle = AlertStyle.VIBRATE,
    val nag: Boolean = true,
    val window: DateWindow = DateWindow(),
    val groupId: String? = null,
    val enabled: Boolean = true,
    val createdAt: LocalDateTime = LocalDateTime.now(),
)

/** Record that a task was done for one date */
data class Completion(val taskId: String, val date: LocalDate, val completedAt: LocalDateTime)

/** Everything saved in the data file */
data class AppData(
    val tasks: List<Task> = emptyList(),
    val completions: List<Completion> = emptyList(),
    val groups: List<Group> = emptyList(),
) {
    /** All tasks with the dates they really run: the group's for a task in a group */
    val scheduledTasks: List<Task> get() = tasks.map { task ->
        groupOf(task)?.let { group -> task.copy(window = group.window) } ?: task
    }

    /** Find the group a task belongs to */
    fun groupOf(task: Task): Group? = groups.firstOrNull { group -> group.id == task.groupId }

    /** Check whether a task was marked done for a date */
    fun isDone(taskId: String, date: LocalDate): Boolean =
        completions.any { completion -> completion.taskId == taskId && completion.date == date }
}

/**
 * Hold the user's settings
 *
 * @property quietUntil no task starts reminding before this time of day, except alarms
 * @property nagIntervalMinutes one of [NAG_INTERVALS]
 * @property cutoff when repeating stops; a time before noon, midnight included, is on the next day
 */
data class Settings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val quietUntil: LocalTime = LocalTime.of(9, 0),
    val nagIntervalMinutes: Int = 60,
    val cutoff: LocalTime = LocalTime.MIDNIGHT,
)

val NAG_INTERVALS = listOf(15, 30, 60, 120)

private val DATE_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("MMM d, yyyy")
private val TIME_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("h:mm a")

/** Format a time such as 9:00 AM */
fun LocalTime.label(): String = format(TIME_FORMAT)

/** Format a date such as Mar 1, 2027 */
fun LocalDate.label(): String = format(DATE_FORMAT)

/** Describe a date range, or return null when it has no limits */
fun DateWindow.label(): String? = when {
    start != null && end != null -> "${start.label()} – ${end.label()}"
    start != null -> "From ${start.label()}"
    end != null -> "Until ${end.label()}"
    else -> null
}

/** Format one of [NAG_INTERVALS], such as "30 min" or "2 hours" */
fun intervalLabel(minutes: Int): String = when {
    minutes < 60 -> "$minutes min"
    minutes == 60 -> "1 hour"
    else -> "${minutes / 60} hours"
}
