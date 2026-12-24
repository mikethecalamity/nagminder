package com.nagminder.app

import android.Manifest
import android.content.Intent
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nagminder.app.ui.HomeScreen
import com.nagminder.app.ui.NagMinderTheme
import com.nagminder.app.ui.SettingsScreen
import com.nagminder.app.ui.TaskEditor
import com.nagminder.app.ui.isDark

private const val HOME = "home"
private const val SETTINGS = "settings"
private const val EDIT_PREFIX = "edit:"

/** Host the app and bring reminders up to date whenever it is opened */
class MainActivity : ComponentActivity() {
    companion object {
        /** Opens the app on the Today list, from a notification */
        const val ACTION_SHOW_TODAY = "com.nagminder.app.SHOW_TODAY"
    }

    private val viewModel: MainViewModel by viewModels()
    private var showTodayRequests by mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // Only a fresh open checks; returning to an app that is already open does not
        if (savedInstanceState == null) viewModel.checkForUpdateOnLaunch()
        setContent {
            val settings by engine.settings.collectAsStateWithLifecycle()
            val dark = isDark(settings.themeMode)
            // Match the status and navigation bar icons to the chosen theme, not just the system one
            LaunchedEffect(dark) {
                val barStyle = if (dark) SystemBarStyle.dark(Color.TRANSPARENT)
                else SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                enableEdgeToEdge(statusBarStyle = barStyle, navigationBarStyle = barStyle)
            }
            NagMinderTheme(dark) { AppRoot(viewModel, showTodayRequests) }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.action == ACTION_SHOW_TODAY) showTodayRequests++
    }

    override fun onStart() {
        super.onStart()
        engine.refresh()
    }
}

/**
 * Show the current screen, kept as a saveable route string: home, settings or edit:taskId (no id adds a task)
 *
 * @param viewModel the [MainViewModel] to use
 * @param showTodayRequests goes up each time a notification asks for the Today list
 */
@Composable
private fun AppRoot(viewModel: MainViewModel, showTodayRequests: Int) {
    var screen by rememberSaveable { mutableStateOf(HOME) }
    val launchUpdate by viewModel.launchUpdate.collectAsStateWithLifecycle()
    val context = LocalContext.current
    // Reminders that came due before the permission was given are shown as soon as it is
    val notificationPermission =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { context.engine.refresh() }

    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !Notifier.canNotify(context) &&
            SettingsStore.firstNotificationPermissionAsk(context)
        ) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    LaunchedEffect(showTodayRequests) { if (showTodayRequests > 0) screen = HOME }
    BackHandler(enabled = screen != HOME) { screen = HOME }

    when {
        screen == SETTINGS -> SettingsScreen(viewModel, onBack = { screen = HOME })
        screen.startsWith(EDIT_PREFIX) -> TaskEditor(screen.removePrefix(EDIT_PREFIX), onClose = { screen = HOME })
        else -> HomeScreen(
            viewModel,
            onEdit = { taskId -> screen = EDIT_PREFIX + taskId },
            onAdd = { screen = EDIT_PREFIX },
            onOpenSettings = { screen = SETTINGS },
        )
    }

    launchUpdate?.let { release ->
        AlertDialog(
            onDismissRequest = viewModel::dismissLaunchUpdate,
            title = { Text("Update available") },
            text = {
                Text("Version ${release.version} is available (you have ${BuildConfig.VERSION_NAME}). Update now?")
            },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.dismissLaunchUpdate()
                    viewModel.installUpdate(release)
                }) { Text("Update now") }
            },
            dismissButton = { TextButton(onClick = viewModel::dismissLaunchUpdate) { Text("Later") } },
        )
    }
}
