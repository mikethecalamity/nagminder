package com.nagminder.app

import android.app.Application
import android.content.Context
import android.content.SharedPreferences
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZonedDateTime
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** Create the one [Engine] shared by the screens, the alarm page and the receiver */
class NagMinderApp : Application() {
    lateinit var engine: Engine
        private set

    override fun onCreate() {
        super.onCreate()
        Notifier.createChannels(this)
        engine = Engine(this)
    }
}

/** The app's [Engine] */
val Context.engine: Engine get() = (applicationContext as NagMinderApp).engine

/**
 * Own the saved data and keep the notifications and the alarm in step with it
 *
 * Every change is saved and then replanned, and all of them run one at a time, so a Done tap in the notification
 * shade cannot overwrite a change made in the open app.
 *
 * @param context the application [Context]
 */
class Engine(private val context: Context) {
    private companion object {
        const val ALERTED_PREFERENCES = "alerted"
        const val SNOOZED_PREFERENCES = "snoozed"
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(1))
    private val alertedPreferences = context.getSharedPreferences(ALERTED_PREFERENCES, Context.MODE_PRIVATE)
    private val snoozedPreferences = context.getSharedPreferences(SNOOZED_PREFERENCES, Context.MODE_PRIVATE)
    private val mutableSnoozedUntil = MutableStateFlow(snoozedPreferences.loadTimes())
    private val mutableData = MutableStateFlow(Store.prune(Store.load(context.filesDir), LocalDate.now()))
    private val mutableSettings = MutableStateFlow(SettingsStore.load(context))

    val data: StateFlow<AppData> = mutableData.asStateFlow()

    val settings: StateFlow<Settings> = mutableSettings.asStateFlow()

    /** When each snoozed task may alert again, by task id; can hold snoozes that just ended */
    val snoozedUntil: StateFlow<Map<String, Instant>> = mutableSnoozedUntil.asStateFlow()

    /** Bring the notifications and the alarm up to date; safe to call at any time */
    fun refresh(): Job = scope.launch { replan() }

    /**
     * Add a task, or replace the one with the same id; its snooze ends, since the times may have changed
     *
     * @param task the [Task] to save
     */
    fun saveTask(task: Task): Job = change { data ->
        saveSnoozedUntil(snoozedUntil.value - task.id)
        if (data.tasks.none { existing -> existing.id == task.id }) data.copy(tasks = data.tasks + task)
        else data.copy(tasks = data.tasks.map { existing -> if (existing.id == task.id) task else existing })
    }

    /**
     * Add a group, or replace the one with the same id
     *
     * @param group the [Group] to save
     */
    fun saveGroup(group: Group): Job = change { data ->
        if (data.groups.none { existing -> existing.id == group.id }) data.copy(groups = data.groups + group)
        else data.copy(groups = data.groups.map { existing -> if (existing.id == group.id) group else existing })
    }

    /**
     * Delete a group but keep its tasks, which take over its dates so a finished season does not start up again
     *
     * @param group the [Group] to delete
     */
    fun deleteGroup(group: Group): Job = change { data ->
        data.copy(
            tasks = data.scheduledTasks.map { task ->
                if (task.groupId == group.id) task.copy(groupId = null) else task
            },
            groups = data.groups.filterNot { existing -> existing.id == group.id },
        )
    }

    /**
     * Silence a task for one repeat interval; changes nothing when the task is not reminding now
     *
     * @param taskId the task id
     */
    fun snooze(taskId: String): Job = scope.launch {
        val task = data.value.scheduledTasks.firstOrNull { task -> task.id == taskId }
        val until = task?.let { snoozeEnd(task, data.value.completions, settings.value, ZonedDateTime.now()) }
        if (until != null) saveSnoozedUntil(snoozedUntil.value + (taskId to until.toInstant()))
        replan()
    }

    /**
     * Delete a task and its completions
     *
     * @param taskId the task id
     */
    fun deleteTask(taskId: String): Job = change { data ->
        data.copy(
            tasks = data.tasks.filterNot { task -> task.id == taskId },
            completions = data.completions.filterNot { completion -> completion.taskId == taskId },
        )
    }

    /**
     * Mark a task done for a date; a repeated tap or an unknown task changes nothing
     *
     * @param taskId the task id
     * @param date the date it was due
     */
    fun markDone(taskId: String, date: LocalDate): Job = change { data ->
        if (data.tasks.none { task -> task.id == taskId } || data.isDone(taskId, date)) data
        else data.copy(completions = data.completions + Completion(taskId, date, LocalDateTime.now()))
    }

    /**
     * Take back a completion; a nagging task resumes at its next repeat rather than right away
     *
     * @param task the [Task]
     * @param date the date it was due
     */
    fun undoDone(task: Task, date: LocalDate): Job = scope.launch {
        if (task.nag) alertedPreferences.saveTimes(alertedPreferences.loadTimes() + (task.id to Instant.now()))
        save(mutableData.value.run {
            copy(completions = completions.filterNot { done -> done.taskId == task.id && done.date == date })
        })
        replan()
    }

    /**
     * Change the settings
     *
     * @param change returns the new settings from the current ones
     */
    fun updateSettings(change: (Settings) -> Settings): Job = scope.launch {
        mutableSettings.value = change(mutableSettings.value)
        SettingsStore.save(context, mutableSettings.value)
        replan()
    }

    private fun change(change: (AppData) -> AppData): Job = scope.launch {
        save(change(mutableData.value))
        replan()
    }

    private fun save(data: AppData) {
        if (data == mutableData.value) return
        mutableData.value = data
        Store.save(context.filesDir, data)
    }

    private fun replan() {
        val now = ZonedDateTime.now()
        val alertedAt = alertedPreferences.loadTimes()
        val plan = plan(
            data.value.scheduledTasks, data.value.completions, settings.value, now, alertedAt, snoozedUntil.value,
        )
        // The alarm comes first, so a failure while posting cannot stop later reminders
        Notifier.setAlarm(context, plan)
        plan.clearNow.forEach { taskId -> Notifier.cancel(context, taskId) }
        // Reminders that could not be shown stay owed until notifications are allowed
        val posted = if (Notifier.canNotify(context)) plan.postNow else emptyList()
        posted.forEach { due -> Notifier.post(context, due, data.value.groupOf(due.task)?.name) }
        alertedPreferences.saveTimes(
            alertedAt - plan.clearNow.toSet() + posted.associate { due -> due.task.id to now.toInstant() },
        )
        saveSnoozedUntil(snoozedUntil.value.filterValues { until -> until.isSnoozeAt(now) })
    }

    private fun saveSnoozedUntil(times: Map<String, Instant>) {
        if (times == mutableSnoozedUntil.value) return
        mutableSnoozedUntil.value = times
        snoozedPreferences.saveTimes(times)
    }

    private fun SharedPreferences.loadTimes(): Map<String, Instant> =
        all.mapValues { (_, millis) -> Instant.ofEpochMilli(millis as Long) }

    private fun SharedPreferences.saveTimes(times: Map<String, Instant>) {
        edit().clear()
            .apply { times.forEach { (taskId, instant) -> putLong(taskId, instant.toEpochMilli()) } }
            .apply()
    }
}
