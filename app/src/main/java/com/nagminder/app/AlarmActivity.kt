package com.nagminder.app

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nagminder.app.ui.NagMinderTheme
import com.nagminder.app.ui.isDark
import java.time.LocalDate
import java.time.ZonedDateTime

/** Fill the screen for an Alarm-style task, over the lock screen */
class AlarmActivity : ComponentActivity() {
    companion object {
        private const val EXTRA_DATE = "date"
        private const val EXTRA_GROUP = "group"
        private const val EXTRA_NAME = "name"
        private const val EXTRA_NOTES = "notes"
        private const val EXTRA_COUNT = "count"
        private const val EXTRA_TIME = "time"

        /**
         * Build the intent that shows a reminder
         *
         * @param context the [Context] to use
         * @param due the reminder to show
         * @param groupName the name of the task's group, or null
         * @return the [Intent]
         */
        fun intent(context: Context, due: Due, groupName: String?): Intent = Intent(context, AlarmActivity::class.java)
            .setData(Notifier.taskUri(due.task.id))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            .putExtra(EXTRA_DATE, due.date.toString())
            .putExtra(EXTRA_GROUP, groupName)
            .putExtra(EXTRA_NAME, due.task.name)
            .putExtra(EXTRA_NOTES, due.task.notes)
            .putExtra(EXTRA_COUNT, due.count)
            .putExtra(EXTRA_TIME, due.firstAt.toLocalTime().label())
    }

    /** An alarm waiting for an answer; [time] is when the task first came due */
    data class Ringing(
        val taskId: String,
        val date: LocalDate,
        val groupName: String?,
        val name: String,
        val notes: String?,
        val count: Int,
        val time: String,
    )

    /** Alarms waiting for an answer, newest last; the page shows one at a time */
    private var ringing by mutableStateOf(emptyList<Ringing>())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        show(intent)
        setContent {
            val settings by engine.settings.collectAsStateWithLifecycle()
            val data by engine.data.collectAsStateWithLifecycle()
            // Drop tasks marked done from the notification while the page is open
            LaunchedEffect(data) { keep { alarm -> !data.isDone(alarm.taskId, alarm.date) } }
            NagMinderTheme(isDark(settings.themeMode)) {
                ringing.firstOrNull()?.let { alarm ->
                    BackHandler { snooze(alarm) }
                    AlarmPage(
                        alarm,
                        onDone = {
                            engine.markDone(alarm.taskId, alarm.date)
                            silence(alarm)
                        },
                        onSnooze = { snooze(alarm) },
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        show(intent)
    }

    private fun show(intent: Intent) {
        val alarm = Ringing(
            taskId = intent.data?.schemeSpecificPart ?: return finish(),
            date = LocalDate.parse(intent.getStringExtra(EXTRA_DATE)),
            groupName = intent.getStringExtra(EXTRA_GROUP),
            name = intent.getStringExtra(EXTRA_NAME).orEmpty(),
            notes = intent.getStringExtra(EXTRA_NOTES),
            count = intent.getIntExtra(EXTRA_COUNT, 1),
            time = intent.getStringExtra(EXTRA_TIME).orEmpty(),
        )
        // An old alarm nobody answered must not hide this one, but another that is still due has to stay
        ringing = ringing.filter { existing -> existing.taskId != alarm.taskId && isReminding(existing) } + alarm
    }

    private fun isReminding(alarm: Ringing): Boolean {
        val now = ZonedDateTime.now()
        val task = engine.data.value.scheduledTasks.firstOrNull { task -> task.id == alarm.taskId }
            // A test alarm has no saved task
            ?: return alarm.date == now.toLocalDate()
        val settings = engine.settings.value
        return currentOccurrences(task, settings, now).any { occurrence ->
            occurrence.date == alarm.date &&
                occurrence.state(engine.data.value.completions, settings, now) is OccurrenceState.Nagging
        }
    }

    private fun snooze(alarm: Ringing) {
        engine.snooze(alarm.taskId)
        silence(alarm)
    }

    /** Stop an alarm's sound and move on to the next one waiting */
    private fun silence(alarm: Ringing) {
        Notifier.cancel(this, alarm.taskId)
        keep { existing -> existing != alarm }
    }

    private fun keep(predicate: (Ringing) -> Boolean) {
        ringing = ringing.filter(predicate)
        if (ringing.isEmpty()) finish()
    }
}

@Composable
private fun AlarmPage(
    alarm: AlarmActivity.Ringing,
    onDone: () -> Unit,
    onSnooze: () -> Unit,
) {
    Surface(Modifier.fillMaxSize()) {
        Column(
            Modifier.safeDrawingPadding().padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Column(
                Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
            ) {
                Icon(
                    painterResource(R.drawable.ic_style_alarm),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(64.dp),
                )
                alarm.groupName?.let {
                    Text(it, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
                }
                Text(alarm.name, style = MaterialTheme.typography.displaySmall, textAlign = TextAlign.Center)
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        "Reminder ${alarm.count} · due since",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        alarm.time,
                        style = MaterialTheme.typography.displayLarge,
                        color = MaterialTheme.colorScheme.primary,
                        textAlign = TextAlign.Center,
                    )
                }
                alarm.notes?.let {
                    Text(it, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
                }
            }
            Button(onClick = onDone, modifier = Modifier.fillMaxWidth().heightIn(min = 72.dp)) {
                Text("Done", style = MaterialTheme.typography.headlineSmall)
            }
            OutlinedButton(onClick = onSnooze, modifier = Modifier.fillMaxWidth().heightIn(min = 72.dp)) {
                Text("Snooze", style = MaterialTheme.typography.headlineSmall)
            }
        }
    }
}
