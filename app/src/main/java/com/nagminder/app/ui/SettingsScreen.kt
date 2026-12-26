package com.nagminder.app.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings as AndroidSettings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nagminder.app.AlertStyle
import com.nagminder.app.BuildConfig
import com.nagminder.app.MainViewModel
import com.nagminder.app.NAG_INTERVALS
import com.nagminder.app.Notifier
import com.nagminder.app.Settings
import com.nagminder.app.ThemeMode
import com.nagminder.app.Updater
import com.nagminder.app.engine
import com.nagminder.app.intervalLabel
import com.nagminder.app.label
import com.nagminder.app.settingsProblem
import java.time.LocalTime

/**
 * Show the reminder, permission and appearance settings
 *
 * @param viewModel the [MainViewModel] to use
 * @param onBack called to return to the main screen
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(viewModel: MainViewModel, onBack: () -> Unit) {
    val context = LocalContext.current
    val engine = context.engine
    val settings by engine.settings.collectAsStateWithLifecycle()
    val updateState by viewModel.updateState.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }

    LaunchedEffect(message) { message?.let { snackbar.showSnackbar(it); viewModel.consumeMessage() } }

    /** Save a time setting, unless it would keep a task from ever reminding */
    fun changeTimes(change: (Settings) -> Settings) {
        val problem = settingsProblem(change(settings), engine.data.value.tasks)
        if (problem == null) engine.updateSettings(change) else viewModel.showMessage(problem)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Settings") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Section("Reminders") {
                TimeSetting(
                    label = "Don't notify before",
                    description = "Quiet hours. Anything due earlier waits until this time.",
                    value = settings.quietUntil,
                ) { picked -> changeTimes { current -> current.copy(quietUntil = picked) } }
                SettingLabel("Repeat every", "How often a task reminds you until it's done")
                IntervalChoice(settings.nagIntervalMinutes) { minutes ->
                    engine.updateSettings { current -> current.copy(nagIntervalMinutes = minutes) }
                }
                SettingLabel("Snooze for", "How long the Snooze button silences a task")
                IntervalChoice(settings.snoozeMinutes) { minutes ->
                    engine.updateSettings { current -> current.copy(snoozeMinutes = minutes) }
                }
                TimeSetting(
                    label = "Stop for the day at",
                    description = "Reminders go quiet then. Anything not done counts as missed.",
                    value = settings.cutoff,
                ) { picked -> changeTimes { current -> current.copy(cutoff = picked) } }
                SettingLabel("Test alerts", "Arrives in 5 seconds. Lock the phone first to see the full-screen alarm.")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AlertStyle.entries.forEach { style ->
                        OutlinedButton(
                            onClick = { Notifier.scheduleTest(context, style) },
                            modifier = Modifier.weight(1f).semantics {
                                contentDescription = "Test ${style.label.lowercase()}"
                            },
                            contentPadding = PaddingValues(horizontal = 8.dp),
                        ) { Text(style.label) }
                    }
                }
            }

            PermissionsSection(context)

            Section("Appearance") {
                ThemeMode.entries.forEach { mode ->
                    RadioSetting(mode.label, selected = settings.themeMode == mode) {
                        engine.updateSettings { current -> current.copy(themeMode = mode) }
                    }
                }
            }

            UpdateSection(updateState, onCheck = viewModel::checkForUpdate, onInstall = viewModel::installUpdate)
        }
    }
}

@Composable
private fun PermissionsSection(context: Context) {
    var canNotify by remember { mutableStateOf(Notifier.canNotify(context)) }
    var canSetExactAlarms by remember { mutableStateOf(Notifier.canSetExactAlarms(context)) }
    var canUseFullScreen by remember { mutableStateOf(Notifier.canUseFullScreen(context)) }
    // Check again when coming back from the Android settings
    LifecycleResumeEffect(Unit) {
        canNotify = Notifier.canNotify(context)
        canSetExactAlarms = Notifier.canSetExactAlarms(context)
        canUseFullScreen = Notifier.canUseFullScreen(context)
        onPauseOrDispose { }
    }
    val packageUri = Uri.parse("package:${context.packageName}")
    val notificationSettings = Intent(AndroidSettings.ACTION_APP_NOTIFICATION_SETTINGS)
        .putExtra(AndroidSettings.EXTRA_APP_PACKAGE, context.packageName)

    Section("Permissions") {
        PermissionSetting("Notifications", "Needed for every reminder", canNotify) {
            context.startActivity(notificationSettings)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            PermissionSetting("Exact alarms", "Without it, reminders can arrive late", canSetExactAlarms) {
                context.startActivity(Intent(AndroidSettings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, packageUri))
            }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            PermissionSetting(
                "Full-screen alarms", "Without it, alarms still sound but only pop up", canUseFullScreen,
            ) {
                context.startActivity(Intent(AndroidSettings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, packageUri))
            }
        }
        TextButton(onClick = { context.startActivity(notificationSettings) }) {
            Text("Notification sounds and channels")
        }
    }
}

@Composable
private fun PermissionSetting(label: String, description: String, allowed: Boolean, onFix: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        SettingLabel(label, description, Modifier.weight(1f).padding(end = 8.dp))
        if (allowed) Text("Allowed", style = MaterialTheme.typography.bodyMedium)
        else {
            Text("Off", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
            TextButton(onClick = onFix) { Text("Allow") }
        }
    }
}

@Composable
private fun TimeSetting(label: String, description: String, value: LocalTime, onPick: (LocalTime) -> Unit) {
    var picking by remember { mutableStateOf(false) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        SettingLabel(label, description, Modifier.weight(1f).padding(end = 8.dp))
        OutlinedButton(onClick = { picking = true }) {
            Text(if (value == LocalTime.MIDNIGHT) "Midnight" else value.label())
        }
    }
    if (picking) TimePick(
        title = label,
        initial = value,
        onDismiss = { picking = false },
        onPick = { picked -> onPick(picked); picking = false },
    )
}

/** Chips rather than a segmented button, so large text wraps to a second row instead of breaking inside a word */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun IntervalChoice(selected: Int, onSelect: (Int) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        NAG_INTERVALS.forEach { minutes ->
            FilterChip(
                selected = selected == minutes,
                onClick = { onSelect(minutes) },
                label = { Text(intervalLabel(minutes)) },
                // The default fill is too faint on a card
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MaterialTheme.colorScheme.primary,
                    selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                ),
            )
        }
    }
}

@Composable
private fun RadioSetting(label: String, selected: Boolean, onSelect: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().selectable(selected = selected, onClick = onSelect, role = Role.RadioButton),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null)
        Spacer(Modifier.width(12.dp))
        Text(label, style = MaterialTheme.typography.bodyLarge)
    }
}

/**
 * Show a switch with a label and a one-line description
 *
 * @param label the setting name
 * @param description what it does
 * @param checked whether it is on
 * @param onChange called with the new value
 */
@Composable
fun SwitchSetting(label: String, description: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.toggleable(value = checked, role = Role.Switch, onValueChange = onChange),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SettingLabel(label, description, Modifier.weight(1f).padding(end = 8.dp))
        Switch(checked = checked, onCheckedChange = null)
    }
}

@Composable
private fun SettingLabel(label: String, description: String, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(label, style = MaterialTheme.typography.bodyLarge)
        Text(
            description,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun UpdateSection(
    state: MainViewModel.UpdateState,
    onCheck: () -> Unit,
    onInstall: (Updater.Release) -> Unit,
) {
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            "Version ${BuildConfig.VERSION_NAME}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        when (state) {
            MainViewModel.UpdateState.Idle -> TextButton(onClick = onCheck) { Text("Check for updates") }
            MainViewModel.UpdateState.Checking -> Text("Checking…", style = MaterialTheme.typography.bodySmall)
            MainViewModel.UpdateState.UpToDate -> TextButton(onClick = onCheck) { Text("Up to date. Check again") }
            is MainViewModel.UpdateState.Available -> Button(onClick = { onInstall(state.release) }) {
                Text("Update to ${state.release.version}")
            }
            MainViewModel.UpdateState.Downloading -> Text("Downloading…", style = MaterialTheme.typography.bodySmall)
            MainViewModel.UpdateState.NeedsPermission -> {
                Text(
                    "Allow \"Install unknown apps\" for NagMinder, then come back and check again",
                    style = MaterialTheme.typography.bodySmall,
                    textAlign = TextAlign.Center,
                )
                TextButton(onClick = onCheck) { Text("Check for updates") }
            }
            is MainViewModel.UpdateState.Failed -> {
                Text(state.reason, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                TextButton(onClick = onCheck) { Text("Try again") }
            }
        }
    }
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            content()
        }
    }
}
