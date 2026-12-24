package com.nagminder.app.ui

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.filled.Settings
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.nagminder.app.AlertStyle
import com.nagminder.app.MainViewModel
import com.nagminder.app.Occurrence
import com.nagminder.app.OccurrenceState
import com.nagminder.app.R
import com.nagminder.app.Task
import com.nagminder.app.engine
import com.nagminder.app.label
import com.nagminder.app.missedOn
import com.nagminder.app.occurrence
import com.nagminder.app.state
import java.time.DayOfWeek
import java.time.ZonedDateTime
import java.time.format.TextStyle
import java.util.Locale
import kotlinx.coroutines.delay

private const val MINUTE_MILLIS = 60_000L
private const val PAUSED_ALPHA = 0.5f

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
    var showMissed by remember { mutableStateOf(false) }

    LaunchedEffect(message) { message?.let { snackbar.showSnackbar(it); viewModel.consumeMessage() } }

    val today = now.toLocalDate()
    val dueToday = data.tasks.mapNotNull { task -> occurrence(task, today, settings, now.zone) }
        .sortedWith(compareBy({ occurrence -> occurrence.firstAt }, { occurrence -> occurrence.task.name.lowercase() }))
    val missed = missedOn(data, today.minusDays(1))

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("NagMinder") },
                actions = {
                    IconButton(onClick = onOpenSettings) {
                        Icon(Icons.Filled.Settings, contentDescription = "Settings")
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
        if (data.tasks.isEmpty()) {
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
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 100.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item { SectionTitle("Today") }
            if (dueToday.isEmpty()) item {
                Text("Nothing due today", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            items(dueToday, key = { occurrence -> "today:${occurrence.task.id}" }) { occurrence ->
                TodayRow(
                    occurrence,
                    occurrence.state(data.completions, settings, now),
                    onCheck = { checked ->
                        if (checked) engine.markDone(occurrence.task.id, today)
                        else engine.undoDone(occurrence.task, today)
                    },
                    onClick = { onEdit(occurrence.task.id) },
                )
            }
            if (missed.isNotEmpty()) item {
                TextButton(onClick = { showMissed = true }) { Text("Missed yesterday: ${missed.size}") }
            }
            item { SectionTitle("All tasks") }
            items(data.tasks.sortedBy { task -> task.name.lowercase() }, key = Task::id) { task ->
                TaskRow(task, onClick = { onEdit(task.id) })
            }
        }
    }

    if (showMissed) AlertDialog(
        onDismissRequest = { showMissed = false },
        title = { Text("Missed yesterday") },
        text = { Text(missed.joinToString("\n", transform = Task::name)) },
        confirmButton = { TextButton(onClick = { showMissed = false }) { Text("OK") } },
    )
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
    onCheck: (Boolean) -> Unit,
    onClick: () -> Unit,
) {
    val (label, color) = when (state) {
        OccurrenceState.Upcoming -> "Upcoming" to MaterialTheme.colorScheme.onSurfaceVariant
        is OccurrenceState.Nagging -> "Reminding (${state.count})" to MaterialTheme.colorScheme.primary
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
                Text(label, style = MaterialTheme.typography.bodySmall, color = color)
            }
            TimeAndStyle(occurrence.firstAt.toLocalTime().label(), task.alertStyle)
        }
    }
}

@Composable
private fun TaskRow(task: Task, onClick: () -> Unit) {
    Card(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Row(
            Modifier.padding(16.dp).alpha(if (task.enabled) 1f else PAUSED_ALPHA),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(task.name, style = MaterialTheme.typography.bodyLarge)
                DayDots(task.days)
                if (!task.enabled) Text("Paused", style = MaterialTheme.typography.bodySmall)
            }
            TimeAndStyle(task.time.label(), task.alertStyle)
        }
    }
}

@Composable
private fun DayDots(days: Set<DayOfWeek>) {
    val spoken = days.sorted().joinToString { day -> day.getDisplayName(TextStyle.FULL, Locale.getDefault()) }
    Row(
        Modifier.clearAndSetSemantics { contentDescription = spoken },
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        DayOfWeek.entries.forEach { day ->
            val active = day in days
            Box(
                Modifier.size(22.dp).clip(CircleShape)
                    .background(if (active) MaterialTheme.colorScheme.primary else Color.Transparent),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    day.name.take(1),
                    style = MaterialTheme.typography.labelSmall,
                    color = if (active) MaterialTheme.colorScheme.onPrimary
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun TimeAndStyle(time: String, style: AlertStyle) {
    Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(time, style = MaterialTheme.typography.bodyMedium)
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
    Text(text, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 8.dp))
}

@get:DrawableRes
private val AlertStyle.icon: Int
    get() = when (this) {
        AlertStyle.SILENT -> R.drawable.ic_style_silent
        AlertStyle.VIBRATE -> R.drawable.ic_style_vibrate
        AlertStyle.ALARM -> R.drawable.ic_style_alarm
    }
