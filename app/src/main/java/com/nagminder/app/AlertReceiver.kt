package com.nagminder.app

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import java.time.LocalDate
import kotlinx.coroutines.Job

/** Handle the reminder alarm and the Done, Snooze and test buttons */
class AlertReceiver : BroadcastReceiver() {
    companion object {
        const val ACTION_WAKE = "com.nagminder.app.WAKE"
        const val ACTION_DONE = "com.nagminder.app.DONE"
        const val ACTION_SNOOZE = "com.nagminder.app.SNOOZE"
        const val ACTION_TEST = "com.nagminder.app.TEST"
        const val EXTRA_DATE = "date"

        /**
         * Build a broadcast to this receiver
         *
         * @param context the [Context] to use
         * @param action one of the actions above
         * @param subject the task id for Done and Snooze, or the style name for a test
         * @return the [Intent]
         */
        fun intent(context: Context, action: String, subject: String = ""): Intent =
            Intent(context, AlertReceiver::class.java).setAction(action).setData(Notifier.taskUri(subject))
    }

    override fun onReceive(context: Context, intent: Intent) {
        val subject = intent.data?.schemeSpecificPart.orEmpty()
        val job = when (intent.action) {
            ACTION_DONE -> {
                // Remove it here too: the engine does not know the notifications of tests and deleted tasks
                Notifier.cancel(context, subject)
                context.engine.markDone(subject, LocalDate.parse(intent.getStringExtra(EXTRA_DATE)))
            }
            ACTION_SNOOZE -> {
                Notifier.cancel(context, subject)
                context.engine.snooze(subject)
            }
            ACTION_TEST -> return Notifier.postTest(context, AlertStyle.valueOf(subject))
            else -> context.engine.refresh()
        }
        finishAfter(job)
    }
}

/** Reschedule after a restart, an app update or a clock change */
class SystemEventReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = finishAfter(context.engine.refresh())
}

/** Keep the phone awake until the engine has saved the change and set the next alarm */
private fun BroadcastReceiver.finishAfter(job: Job) {
    val pending = goAsync()
    job.invokeOnCompletion { pending.finish() }
}
