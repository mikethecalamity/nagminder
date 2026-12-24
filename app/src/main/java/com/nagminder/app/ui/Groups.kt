package com.nagminder.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.nagminder.app.DateWindow
import com.nagminder.app.Group
import com.nagminder.app.label
import java.time.LocalDate

/**
 * Add or edit a group
 *
 * @param existing the [Group] to edit, or null to add one
 * @param onDismiss called when the dialog is cancelled
 * @param onSave called with the new or changed group
 * @param onDelete called to delete the group, or null to offer no delete button
 */
@Composable
fun GroupDialog(
    existing: Group?,
    onDismiss: () -> Unit,
    onSave: (Group) -> Unit,
    onDelete: (() -> Unit)? = null,
) {
    var name by rememberSaveable { mutableStateOf(existing?.name.orEmpty()) }
    var window by rememberSaveable { mutableStateOf(existing?.window ?: DateWindow()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "New group" else "Edit group") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Name, such as a league") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                DateWindowFields(window) { window = it }
                Text(
                    "Every task in the group only reminds you between these dates.",
                    style = MaterialTheme.typography.bodySmall,
                )
                onDelete?.let {
                    TextButton(onClick = it) { Text("Delete group", color = MaterialTheme.colorScheme.error) }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = name.isNotBlank(),
                onClick = {
                    val group = existing ?: Group(name = name)
                    onSave(group.copy(name = name.trim(), window = window))
                },
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/**
 * Show the first and last day of a date range, each optional
 *
 * @param window the current [DateWindow]
 * @param onChange called with the new range
 */
@Composable
fun DateWindowFields(window: DateWindow, onChange: (DateWindow) -> Unit) {
    Column {
        DateField("Starts", "Right away", window.start, maxDate = window.end) { onChange(window.copy(start = it)) }
        DateField("Ends", "Never", window.end, minDate = window.start) { onChange(window.copy(end = it)) }
    }
}

@Composable
private fun DateField(
    label: String,
    unsetLabel: String,
    value: LocalDate?,
    minDate: LocalDate? = null,
    maxDate: LocalDate? = null,
    onChange: (LocalDate?) -> Unit,
) {
    var picking by remember { mutableStateOf(false) }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(onClick = { picking = true }) { Text("$label: ${value?.label() ?: unsetLabel}") }
        if (value != null) TextButton(onClick = { onChange(null) }) { Text("Clear") }
    }
    if (picking) DatePick(
        title = label,
        initial = value ?: minDate ?: maxDate ?: LocalDate.now(),
        minDate = minDate,
        maxDate = maxDate,
        onDismiss = { picking = false },
        onPick = { picked -> onChange(picked); picking = false },
    )
}
