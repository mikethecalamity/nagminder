package com.nagminder.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AssistChip
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nagminder.app.AlertStyle
import com.nagminder.app.DateWindow
import com.nagminder.app.OccurrenceState
import com.nagminder.app.Task
import com.nagminder.app.engine
import com.nagminder.app.hasDaysLeft
import com.nagminder.app.intervalLabel
import com.nagminder.app.isBeforeCutoff
import com.nagminder.app.label
import com.nagminder.app.occurrence
import com.nagminder.app.state
import java.time.DayOfWeek
import java.time.ZonedDateTime
import java.time.format.TextStyle
import java.util.Locale

/**
 * Add or edit a task
 *
 * @param taskId the task to edit, or an unknown id such as "" to add one
 * @param onClose called when the task is saved or deleted, or to go back without saving
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TaskEditor(taskId: String, onClose: () -> Unit) {
    val engine = LocalContext.current.engine
    val settings by engine.settings.collectAsStateWithLifecycle()
    val data by engine.data.collectAsStateWithLifecycle()
    val existing = remember { engine.data.value.tasks.firstOrNull { task -> task.id == taskId } }

    var name by rememberSaveable { mutableStateOf(existing?.name.orEmpty()) }
    var notes by rememberSaveable { mutableStateOf(existing?.notes.orEmpty()) }
    var days by rememberSaveable { mutableStateOf(existing?.days.orEmpty()) }
    var time by rememberSaveable { mutableStateOf(existing?.time ?: settings.quietUntil) }
    var alertStyle by rememberSaveable { mutableStateOf(existing?.alertStyle ?: AlertStyle.VIBRATE) }
    var nag by rememberSaveable { mutableStateOf(existing?.nag ?: true) }
    var window by rememberSaveable { mutableStateOf(existing?.window ?: DateWindow()) }
    var groupId by rememberSaveable { mutableStateOf(existing?.groupId) }
    var enabled by rememberSaveable { mutableStateOf(existing?.enabled ?: true) }
    var pickTime by remember { mutableStateOf(false) }
    var addGroup by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }

    val edited = Task(name = name.trim(), days = days, time = time).let { new ->
        new.copy(
            id = existing?.id ?: new.id,
            notes = notes.trim().ifBlank { null },
            alertStyle = alertStyle,
            nag = nag,
            window = window,
            groupId = groupId,
            enabled = enabled,
            createdAt = existing?.createdAt ?: new.createdAt,
        )
    }
    val inTime = time.isBeforeCutoff(settings.cutoff)
    val now = ZonedDateTime.now()
    val group = data.groupOf(edited)
    val scheduled = edited.copy(window = group?.window ?: window)
    val startsToday = occurrence(scheduled, now.toLocalDate(), settings, now.zone)
        ?.state(data.completions, settings, now) is OccurrenceState.Nagging

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (existing == null) "New task" else "Edit task") },
                navigationIcon = {
                    IconButton(onClick = onClose) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back without saving")
                    }
                },
                actions = {
                    TextButton(
                        enabled = name.isNotBlank() && days.isNotEmpty() && inTime,
                        onClick = { engine.saveTask(edited); onClose() },
                    ) { Text("Save") }
                },
            )
        },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).imePadding().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Name") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = notes,
                onValueChange = { notes = it },
                label = { Text("Notes (optional)") },
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier.fillMaxWidth(),
            )

            Column {
                Text("Days", style = MaterialTheme.typography.titleSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    DayOfWeek.entries.forEach { day ->
                        val dayName = day.getDisplayName(TextStyle.FULL, Locale.getDefault())
                        FilterChip(
                            selected = day in days,
                            onClick = { days = if (day in days) days - day else days + day },
                            label = {
                                Text(day.name.take(1), Modifier.semantics { contentDescription = dayName })
                            },
                        )
                    }
                }
                if (days.isEmpty()) Note("Pick at least one day")
            }

            Column {
                Text("Group", style = MaterialTheme.typography.titleSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(selected = group == null, onClick = { groupId = null }, label = { Text("None") })
                    data.groups.sortedBy { choice -> choice.name.lowercase() }.forEach { choice ->
                        FilterChip(
                            selected = choice == group,
                            onClick = { groupId = choice.id },
                            label = { Text(choice.name) },
                        )
                    }
                    AssistChip(onClick = { addGroup = true }, label = { Text("New group…") })
                }
            }

            Column {
                Text("Dates", style = MaterialTheme.typography.titleSmall)
                if (group == null) DateWindowFields(window) { window = it }
                else Note("Set by ${group.name}: ${group.window.label() ?: "all year"}")
                if (days.isNotEmpty() && enabled && !scheduled.hasDaysLeft(now.toLocalDate())) {
                    Note("None of the chosen days are left in these dates, so this task won't remind you.",
                        MaterialTheme.colorScheme.error)
                }
            }

            Column {
                Text("Time", style = MaterialTheme.typography.titleSmall)
                OutlinedButton(onClick = { pickTime = true }) { Text(time.label()) }
                when {
                    !inTime -> Note(
                        "Reminders stop at ${settings.cutoff.label()}, so this task would never alert. " +
                            "Pick an earlier time, or change \"Stop repeating at\" in Settings.",
                        MaterialTheme.colorScheme.error,
                    )
                    time < settings.quietUntil -> Note(
                        "Quiet hours last until ${settings.quietUntil.label()}, so the first reminder comes then.",
                    )
                }
                if (startsToday) Note("That time has passed today, so reminders start as soon as you save.")
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Alert style", style = MaterialTheme.typography.titleSmall)
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    AlertStyle.entries.forEachIndexed { index, style ->
                        SegmentedButton(
                            selected = alertStyle == style,
                            onClick = { alertStyle = style },
                            shape = SegmentedButtonDefaults.itemShape(index, AlertStyle.entries.size),
                        ) { Text(style.label) }
                    }
                }
                Note(alertStyle.description)
            }

            SwitchSetting(
                label = "Keep reminding until done",
                description = "Every ${intervalLabel(settings.nagIntervalMinutes)} until ${settings.cutoff.label()}",
                checked = nag,
            ) { nag = it }
            SwitchSetting(
                label = "Active",
                description = "Turn off to pause this task without deleting it",
                checked = enabled,
            ) { enabled = it }

            if (existing != null) {
                OutlinedButton(onClick = { confirmDelete = true }, modifier = Modifier.fillMaxWidth()) {
                    Text("Delete task", color = MaterialTheme.colorScheme.error)
                }
            }
        }
    }

    if (pickTime) TimePick(
        title = "First reminder of the day",
        initial = time,
        onDismiss = { pickTime = false },
        onPick = { picked -> time = picked; pickTime = false },
    )
    if (addGroup) GroupDialog(
        existing = null,
        onDismiss = { addGroup = false },
        onSave = { created ->
            engine.saveGroup(created)
            groupId = created.id
            addGroup = false
        },
    )
    if (confirmDelete) ConfirmDialog(
        title = "Delete ${existing?.name}?",
        text = "Its reminders stop and its history is removed. This can't be undone.",
        confirmLabel = "Delete",
        destructive = true,
        onDismiss = { confirmDelete = false },
        onConfirm = { engine.deleteTask(taskId); onClose() },
    )
}

@Composable
private fun Note(text: String, color: Color = MaterialTheme.colorScheme.onSurfaceVariant) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = color)
}
