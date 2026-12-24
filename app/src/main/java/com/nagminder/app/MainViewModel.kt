package com.nagminder.app

import android.app.Application
import android.content.Context
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Hold the state of the in-app updater and the snackbar message; tasks and settings live in the [Engine]
 *
 * @param application the [Application] to use
 */
class MainViewModel(application: Application) : AndroidViewModel(application) {
    private companion object {
        const val TAG = "MainViewModel"
    }

    private val mutableMessage = MutableStateFlow<String?>(null)
    private val mutableUpdateState = MutableStateFlow<UpdateState>(UpdateState.Idle)
    private val mutableLaunchUpdate = MutableStateFlow<Updater.Release?>(null)

    /** One-off message for a snackbar */
    val message: StateFlow<String?> = mutableMessage.asStateFlow()

    /** Progress of the in-app updater */
    val updateState: StateFlow<UpdateState> = mutableUpdateState.asStateFlow()

    /** Newer release found when the app was opened, waiting for the update pop-up */
    val launchUpdate: StateFlow<Updater.Release?> = mutableLaunchUpdate.asStateFlow()

    private val context: Context get() = getApplication()

    /** Steps of checking for, downloading and installing an update */
    sealed interface UpdateState {
        data object Idle : UpdateState
        data object Checking : UpdateState
        data object UpToDate : UpdateState
        data class Available(val release: Updater.Release) : UpdateState
        data object Downloading : UpdateState
        data object NeedsPermission : UpdateState
        data class Failed(val reason: String) : UpdateState
    }

    /** Mark the snackbar message as shown */
    fun consumeMessage() {
        mutableMessage.value = null
    }

    /**
     * Show a message in the snackbar
     *
     * @param text the message
     */
    fun showMessage(text: String) {
        mutableMessage.value = text
    }

    /** Ask GitHub whether a newer release exists */
    fun checkForUpdate() = viewModelScope.launch(Dispatchers.IO) {
        mutableUpdateState.value = UpdateState.Checking
        try {
            val release = Updater.latestRelease()
            mutableUpdateState.value = if (Updater.isNewer(release.version, BuildConfig.VERSION_NAME)) {
                UpdateState.Available(release)
            }
            else {
                UpdateState.UpToDate
            }
        }
        catch (e: IOException) {
            Log.w(TAG, "Failed to check for updates", e)
            mutableUpdateState.value = UpdateState.Failed("Could not reach GitHub")
        }
        catch (e: IllegalStateException) {
            Log.w(TAG, "Failed to read the latest release", e)
            mutableUpdateState.value = UpdateState.Failed(e.message ?: "Could not read the latest release")
        }
    }

    /** Quietly check for a newer release when the app is freshly opened; failures are ignored */
    fun checkForUpdateOnLaunch() = viewModelScope.launch(Dispatchers.IO) {
        try {
            val release = Updater.latestRelease()
            if (Updater.isNewer(release.version, BuildConfig.VERSION_NAME)) mutableLaunchUpdate.value = release
        }
        catch (e: IOException) {
            Log.i(TAG, "Skipped the launch update check", e)
        }
        catch (e: IllegalStateException) {
            Log.i(TAG, "Skipped the launch update check", e)
        }
    }

    /** Close the launch update pop-up */
    fun dismissLaunchUpdate() {
        mutableLaunchUpdate.value = null
    }

    /**
     * Download a release and open the Android installer, or the install permission setting when it is missing
     *
     * @param release the [Updater.Release] to install
     */
    fun installUpdate(release: Updater.Release) = viewModelScope.launch(Dispatchers.IO) {
        if (!Updater.canInstall(context)) {
            mutableUpdateState.value = UpdateState.NeedsPermission
            mutableMessage.value = "Allow installing apps for NagMinder, then try the update again"
            Updater.openInstallPermissionSettings(context)
            return@launch
        }
        mutableUpdateState.value = UpdateState.Downloading
        mutableMessage.value = "Downloading ${release.version}…"
        try {
            val apk = Updater.download(context, release)
            mutableUpdateState.value = UpdateState.Available(release)
            Updater.install(context, apk)
        }
        catch (e: IOException) {
            Log.w(TAG, "Failed to download ${release.apkUrl}", e)
            mutableUpdateState.value = UpdateState.Failed("Download failed")
            mutableMessage.value = "Update download failed"
        }
    }
}
