package com.nagminder.app.ui

import androidx.annotation.DrawableRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FabPosition
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.nagminder.app.AlertStyle
import com.nagminder.app.Group
import com.nagminder.app.MainViewModel
import com.nagminder.app.Occurrence
import com.nagminder.app.OccurrenceState
import com.nagminder.app.R
import com.nagminder.app.Task
import com.nagminder.app.currentOccurrences
import com.nagminder.app.engine
import com.nagminder.app.hasDaysLeft
import com.nagminder.app.isSnoozeAt
import com.nagminder.app.label
import com.nagminder.app.missedOn
import com.nagminder.app.state
import java.time.Instant
import java.time.LocalDate
import java.time.ZonedDateTime
import kotlinx.coroutines.delay

private const val MINUTE_MILLIS = 60_000L
private const val INACTIVE_ALPHA = 0.5f

/**
 * Show today's tasks and the full task list
 *
 * @param viewModel the [MainViewModel] to use
 * @param onEdit called with the id of a tapped task
 * @param onAdd called to add a task
 * @param onOpenSettings called to open the settings
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(viewModel: MainViewModel, onEdit: (String) -> Unit, onAdd: () -> Unit, onOpenSettings: () -> Unit) {
    val engine = LocalContext.current.engine
    val data by engine.data.collectAsStateWithLifecycle()
    val settings by engine.settings.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    val now by currentMinute()
    val snackbar = remember { SnackbarHostState() }
    val snoozedUntil by engine.snoozedUntil.collectAsStateWithLifecycle()
    var editGroup by remember { mutableStateOf<Group?>(null) }
    var deleteGroup by remember { mutableStateOf<Group?>(null) }
    var showMissed by remember { mutableStateOf(false) }

    LaunchedEffect(message) { message?.let { snackbar.showSnackbar(it); viewModel.consumeMessage() } }

    val today = now.toLocalDate()
    val dueToday = data.scheduledTasks.flatMap { task -> currentOccurrences(task, settings, now) }
        .sortedWith(compareBy({ occurrence -> occurrence.firstAt }, { occurrence -> occurrence.task.name.lowercase() }))
    // A season's last evening can run past midnight, when it has no days left but is not over
    fun isActive(task: Task) = task.hasDaysLeft(today) || currentOccurrences(task, settings, now).isNotEmpty()
    val missed = missedOn(data, today.minusDays(1), settings, now)

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("NagMinder") },
                actions = {
                    IconButton(onClick = onOpenSettings) {
                        Icon(Icons.Outlined.Settings, contentDescription = "Settings")
                    }
                },
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = onAdd, shape = CircleShape, modifier = Modifier.size(64.dp)) {
                Icon(Icons.Filled.Add, contentDescription = "Add task", modifier = Modifier.size(32.dp))
            }
        },
        floatingActionButtonPosition = FabPosition.Center,
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        if (data.tasks.isEmpty() && data.groups.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(padding).padding(32.dp), contentAlignment = Alignment.Center) {
                Text(
                    "Add a task to get reminded on certain days",
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            return@Scaffold
        }
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 0.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item { SectionTitle("Today") }
            if (dueToday.isEmpty()) item {
                Text("Nothing due today", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            items(dueToday, key = { occurrence -> "${occurrence.date}:${occurrence.task.id}" }) { occurrence ->
                TodayRow(
                    occurrence,
                    occurrence.state(data.completions, settings, now),
                    groupName = data.groupOf(occurrence.task)?.name,
                    isYesterday = occurrence.date != today,
                    snoozedUntil = snoozedUntil[occurrence.task.id]?.takeIf { until -> until.isSnoozeAt(now) },
                    onCheck = { checked ->
                        if (checked) engine.markDone(occurrence.task.id, occurrence.date)
                        else engine.undoDone(occurrence.task, occurrence.date)
                    },
                    onClick = { onEdit(occurrence.task.id) },
                )
            }
            if (missed.isNotEmpty()) item {
                TextButton(onClick = { showMissed = true }) { Text("Missed yesterday: ${missed.size}") }
            }
            data.groups.sortedBy { group -> group.name.lowercase() }.forEach { group ->
                item(key = group.id) { GroupTitle(group, onClick = { editGroup = group }) }
                // Through the week, so a group reads as its schedule
                val groupTasks = data.scheduledTasks.filter { task -> task.groupId == group.id }
                    .sortedWith(compareBy({ task -> task.days.min() }, Task::time))
                items(groupTasks, key = Task::id) { task ->
                    TaskRow(task, today, isActive(task), showDates = false, onClick = { onEdit(task.id) })
                }
            }
            val otherTasks = data.tasks.filter { task -> data.groupOf(task) == null }
            if (otherTasks.isNotEmpty()) item {
                SectionTitle(if (data.groups.isEmpty()) "All tasks" else "Other tasks")
            }
            items(otherTasks.sortedBy { task -> task.name.lowercase() }, key = Task::id) { task ->
                TaskRow(task, today, isActive(task), showDates = true, onClick = { onEdit(task.id) })
            }
        }
    }

    editGroup?.let { group ->
        GroupDialog(
            existing = group,
            onDismiss = { editGroup = null },
            onSave = { changed ->
                engine.saveGroup(changed)
                editGroup = null
            },
            onDelete = {
                deleteGroup = group
                editGroup = null
            },
        )
    }
    deleteGroup?.let { group ->
        ConfirmDialog(
            title = "Delete ${group.name}?",
            text = "Its tasks are kept, with the group's dates",
            confirmLabel = "Delete",
            destructive = true,
            onDismiss = { deleteGroup = null },
            onConfirm = {
                engine.deleteGroup(group)
                deleteGroup = null
            },
        )
    }
    if (showMissed) AlertDialog(
        onDismissRequest = { showMissed = false },
        title = { Text("Missed yesterday") },
        text = { Text(missed.joinToString("\n", transform = Task::name)) },
        confirmButton = { TextButton(onClick = { showMissed = false }) { Text("OK") } },
    )
}

@Composable
private fun GroupTitle(group: Group, onClick: () -> Unit) {
    Row(
        Modifier.padding(top = 12.dp).fillMaxWidth().clickable(onClickLabel = "Edit group", onClick = onClick)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(group.name, style = MaterialTheme.typography.titleMedium)
            group.window.label()?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Icon(
            Icons.Outlined.Edit,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp),
        )
    }
}

/** The current time, updated on every full minute while the screen is visible */
@Composable
private fun currentMinute(): State<ZonedDateTime> {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    return produceState(ZonedDateTime.now(), lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                value = ZonedDateTime.now()
                delay(MINUTE_MILLIS - System.currentTimeMillis() % MINUTE_MILLIS)
            }
        }
    }
}

@Composable
private fun TodayRow(
    occurrence: Occurrence,
    state: OccurrenceState,
    groupName: String?,
    isYesterday: Boolean,
    snoozedUntil: Instant?,
    onCheck: (Boolean) -> Unit,
    onClick: () -> Unit,
) {
    val (label, color) = when (state) {
        OccurrenceState.Upcoming -> "Upcoming" to MaterialTheme.colorScheme.onSurfaceVariant
        is OccurrenceState.Nagging -> {
            val snoozeEnd = snoozedUntil?.atZone(occurrence.firstAt.zone)
            when {
                // The only accent on the list, so it shows what needs attention now
                snoozeEnd == null -> "Reminder ${state.count}" to MaterialTheme.colorScheme.primary
                snoozeEnd.isBefore(occurrence.cutoffAt) ->
                    "Snoozed until ${snoozeEnd.toLocalTime().label()}" to MaterialTheme.colorScheme.onSurfaceVariant
                else -> "Snoozed until its next day" to MaterialTheme.colorScheme.onSurfaceVariant
            }
        }
        is OccurrenceState.Done ->
            "Done at ${state.at.toLocalTime().label()}" to MaterialTheme.colorScheme.onSurfaceVariant
        OccurrenceState.Missed -> "Missed" to MaterialTheme.colorScheme.error
    }
    val task = occurrence.task
    Card(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(end = 16.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Checkbox(
                checked = state is OccurrenceState.Done,
                onCheckedChange = onCheck,
                modifier = Modifier.semantics { contentDescription = "${task.name} done" },
            )
            Column(Modifier.weight(1f)) {
                Text(task.name, style = MaterialTheme.typography.bodyLarge)
                Text(
                    listOfNotNull("Yesterday".takeIf { isYesterday }, groupName, label).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = color,
                )
            }
            TimeAndStyle(occurrence.firstAt.toLocalTime().label(), task.alertStyle)
        }
    }
}

@Composable
private fun TaskRow(task: Task, today: LocalDate, isActive: Boolean, showDates: Boolean, onClick: () -> Unit) {
    Card(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Row(
            Modifier.padding(16.dp).alpha(if (isActive) 1f else INACTIVE_ALPHA),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(task.name, style = MaterialTheme.typography.bodyLarge)
                WeekStrip(task.days, today.dayOfWeek)
                val dates = if (showDates) task.window.label() else null
                val note = when {
                    !task.enabled -> "Paused"
                    isActive -> dates
                    task.window.end?.isBefore(today) != true -> "No days left in its dates"
                    showDates -> "Ended ${task.window.end.label()}"
                    else -> "Ended"
                }
                note?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
            }
            TimeAndStyle(task.time.label(), task.alertStyle)
        }
    }
}

@Composable
private fun TimeAndStyle(time: String, style: AlertStyle) {
    Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        // Digits of equal width, so the times line up from row to row
        Text(time, style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"))
        Icon(
            painterResource(style.icon),
            contentDescription = style.label,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp),
        )
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(text, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 16.dp))
}

@get:DrawableRes
private val AlertStyle.icon: Int
    get() = when (this) {
        AlertStyle.SILENT -> R.drawable.ic_style_silent
        AlertStyle.VIBRATE -> R.drawable.ic_style_vibrate
        AlertStyle.ALARM -> R.drawable.ic_style_alarm
    }
