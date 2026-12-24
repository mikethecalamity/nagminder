package com.nagminder.app

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import java.time.LocalDate

/** Handle the reminder alarm, the Done and test buttons, and restarts, app updates and clock changes */
class AlertReceiver : BroadcastReceiver() {
    companion object {
        const val ACTION_WAKE = "com.nagminder.app.WAKE"
        const val ACTION_DONE = "com.nagminder.app.DONE"
        const val ACTION_TEST = "com.nagminder.app.TEST"
        const val EXTRA_DATE = "date"

        /**
         * Build a broadcast to this receiver
         *
         * @param context the [Context] to use
         * @param action one of the actions above
         * @param subject the task id for Done, or the style name for a test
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
            ACTION_TEST -> return Notifier.postTest(context, AlertStyle.valueOf(subject))
            else -> context.engine.refresh()
        }
        // Keeps the phone awake until the change is saved and the next alarm is set
        val pending = goAsync()
        job.invokeOnCompletion { pending.finish() }
    }
}
