package com.nagminder.app

import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import java.time.ZonedDateTime

/** Post notifications and set alarms: everything the [Engine] needs from Android */
object Notifier {
    // Android fixes a channel's sound and importance once created, so a behavior change needs a new version suffix
    private val CHANNEL_IDS = mapOf(
        AlertStyle.SILENT to "silent_v1",
        AlertStyle.VIBRATE to "vibrate_v1",
        AlertStyle.ALARM to "alarm_v1",
    )
    // The notification tag is the task id, so every task has its own notification and the number is the same for all
    private const val NOTIFICATION_ID = 1
    private const val PENDING_FLAGS = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    private const val TEST_DELAY_MILLIS = 5_000L

    /**
     * Create one notification channel for each alert style; does nothing for those that exist
     *
     * @param context the [Context] to use
     */
    fun createChannels(context: Context) {
        val channels = AlertStyle.entries.map { style ->
            val importance = if (style == AlertStyle.SILENT) NotificationManager.IMPORTANCE_LOW
            else NotificationManager.IMPORTANCE_HIGH
            NotificationChannel(CHANNEL_IDS.getValue(style), style.label, importance).apply {
                description = style.description
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                enableVibration(style != AlertStyle.SILENT)
                if (style == AlertStyle.ALARM) {
                    val attributes = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
                    setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM), attributes)
                }
                else {
                    setSound(null, null)
                }
            }
        }
        context.getSystemService(NotificationManager::class.java).createNotificationChannels(channels)
    }

    /** Check whether the app may post notifications */
    fun canNotify(context: Context): Boolean = NotificationManagerCompat.from(context).areNotificationsEnabled()

    /** Check whether the app may set exact alarms, a permission that exists since Android 12 */
    fun canSetExactAlarms(context: Context): Boolean = Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
        context.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()

    /** Check whether the app may open the full-screen alarm page, a user setting since Android 14 */
    fun canUseFullScreen(context: Context): Boolean = Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE ||
        context.getSystemService(NotificationManager::class.java).canUseFullScreenIntent()

    /** Check whether Do Not Disturb is on, in any of its modes */
    private fun isDoNotDisturb(context: Context): Boolean =
        when (context.getSystemService(NotificationManager::class.java).currentInterruptionFilter) {
            NotificationManager.INTERRUPTION_FILTER_ALL, NotificationManager.INTERRUPTION_FILTER_UNKNOWN -> false
            else -> true
        }

    /**
     * Alert for a task, replacing its earlier notification
     *
     * @param context the [Context] to use
     * @param due the reminder to show
     * @param groupName the name of the task's group, or null
     */
    @SuppressLint("MissingPermission") // The engine checks canNotify first, and Android ignores the post otherwise
    fun post(context: Context, due: Due, groupName: String? = null) {
        // Android lets alarm sounds through Do Not Disturb, so an alarm is posted silently while it is on.
        // It already silences the other styles by itself.
        val isAlarm = due.task.alertStyle == AlertStyle.ALARM && !isDoNotDisturb(context)
        val style = if (due.task.alertStyle == AlertStyle.ALARM && !isAlarm) AlertStyle.SILENT else due.task.alertStyle
        val text = listOfNotNull(due.task.notes, due.reminderText()).joinToString("\n")
        val done = AlertReceiver.intent(context, AlertReceiver.ACTION_DONE, due.task.id)
            .putExtra(AlertReceiver.EXTRA_DATE, due.date.toString())
        val snooze = AlertReceiver.intent(context, AlertReceiver.ACTION_SNOOZE, due.task.id)
        val open = Intent(context, MainActivity::class.java).setAction(MainActivity.ACTION_SHOW_TODAY)
        val builder = NotificationCompat.Builder(context, CHANNEL_IDS.getValue(style))
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(listOfNotNull(groupName, due.task.name).joinToString(": "))
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setCategory(if (isAlarm) NotificationCompat.CATEGORY_ALARM else NotificationCompat.CATEGORY_REMINDER)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(PendingIntent.getActivity(context, 0, open, PENDING_FLAGS))
            .addAction(0, "Done", PendingIntent.getBroadcast(context, 0, done, PENDING_FLAGS))
            .addAction(0, "Snooze", PendingIntent.getBroadcast(context, 0, snooze, PENDING_FLAGS))
            .setOnlyAlertOnce(false)
            // Tapping an alarm has to remove it, or its sound would keep looping behind the open app
            .setAutoCancel(isAlarm)
        if (isAlarm) {
            val page = AlarmActivity.intent(context, due, groupName)
            builder.setFullScreenIntent(PendingIntent.getActivity(context, 0, page, PENDING_FLAGS), true)
        }
        val notification = builder.build()
        if (isAlarm) notification.flags = notification.flags or Notification.FLAG_INSISTENT
        // Android opens the full-screen page only for a new notification, not an update, so remove the old one first
        cancel(context, due.task.id)
        NotificationManagerCompat.from(context).notify(due.task.id, NOTIFICATION_ID, notification)
    }

    /**
     * Remove a task's notification, which also stops its sound
     *
     * @param context the [Context] to use
     * @param taskId the task id
     */
    fun cancel(context: Context, taskId: String) =
        NotificationManagerCompat.from(context).cancel(taskId, NOTIFICATION_ID)

    /**
     * Set the app's single alarm to the plan's next wake, or remove it when nothing is scheduled
     *
     * @param context the [Context] to use
     * @param plan the current [Plan]
     */
    fun setAlarm(context: Context, plan: Plan) {
        val intent = AlertReceiver.intent(context, AlertReceiver.ACTION_WAKE)
        val wake = PendingIntent.getBroadcast(context, 0, intent, PENDING_FLAGS)
        if (plan.nextWake == null) context.getSystemService(AlarmManager::class.java).cancel(wake)
        else setAlarm(context, plan.nextWake.toInstant().toEpochMilli(), plan.nextWakeIsAlarm, wake)
    }

    /**
     * Post a sample notification in five seconds, leaving time to lock the phone
     *
     * @param context the [Context] to use
     * @param style the [AlertStyle] to try
     */
    fun scheduleTest(context: Context, style: AlertStyle) {
        val intent = AlertReceiver.intent(context, AlertReceiver.ACTION_TEST, style.name)
        val test = PendingIntent.getBroadcast(context, 0, intent, PENDING_FLAGS)
        setAlarm(context, System.currentTimeMillis() + TEST_DELAY_MILLIS, isAlarm = true, test)
    }

    /** Post the sample notification for a style; its buttons only remove it, since no such task is saved */
    fun postTest(context: Context, style: AlertStyle) {
        val now = ZonedDateTime.now()
        val task = Task(
            id = "test-${style.name}",
            name = "Test ${style.label.lowercase()}",
            days = setOf(now.dayOfWeek),
            time = now.toLocalTime(),
            alertStyle = style,
        )
        post(context, Due(task, now.toLocalDate(), 1, now))
    }

    @SuppressLint("MissingPermission") // Checked by canSetExactAlarms
    private fun setAlarm(context: Context, atMillis: Long, isAlarm: Boolean, operation: PendingIntent) {
        val alarms = context.getSystemService(AlarmManager::class.java)
        when {
            !canSetExactAlarms(context) -> alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMillis, operation)
            isAlarm -> {
                val open = Intent(context, MainActivity::class.java).setAction(MainActivity.ACTION_SHOW_TODAY)
                val show = PendingIntent.getActivity(context, 0, open, PENDING_FLAGS)
                alarms.setAlarmClock(AlarmManager.AlarmClockInfo(atMillis, show), operation)
            }
            else -> alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMillis, operation)
        }
    }

    /** Give each task its own [Uri], since intents that differ only in extras would share one PendingIntent */
    fun taskUri(taskId: String): Uri = Uri.fromParts("nagminder", taskId, null)
}

/** Describe a reminder, such as "Reminder 3 · due since 9:00 AM" */
fun Due.reminderText(): String = "Reminder $count · due since ${firstAt.toLocalTime().label()}"
