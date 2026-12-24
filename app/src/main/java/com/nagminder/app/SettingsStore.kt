package com.nagminder.app

import android.content.Context
import java.time.LocalTime

/** Load and save the [Settings] in shared preferences */
object SettingsStore {
    private const val PREFERENCES = "settings"
    private const val THEME_MODE = "themeMode"
    private const val QUIET_UNTIL = "quietUntil"
    private const val NAG_INTERVAL_MINUTES = "nagIntervalMinutes"
    private const val SNOOZE_MINUTES = "snoozeMinutes"
    private const val CUTOFF = "cutoff"
    private const val ASKED_NOTIFICATION_PERMISSION = "askedNotificationPermission"

    /**
     * Load the settings
     *
     * @param context the [Context] to use
     * @return the saved settings, with defaults for anything never saved
     */
    fun load(context: Context): Settings {
        val preferences = context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
        val defaults = Settings()
        val themeName = preferences.getString(THEME_MODE, null)
        return Settings(
            themeMode = ThemeMode.entries.firstOrNull { mode -> mode.name == themeName } ?: defaults.themeMode,
            quietUntil = preferences.getString(QUIET_UNTIL, null)?.let(LocalTime::parse) ?: defaults.quietUntil,
            nagIntervalMinutes = preferences.getInt(NAG_INTERVAL_MINUTES, defaults.nagIntervalMinutes),
            snoozeMinutes = preferences.getInt(SNOOZE_MINUTES, defaults.snoozeMinutes),
            cutoff = preferences.getString(CUTOFF, null)?.let(LocalTime::parse) ?: defaults.cutoff,
        )
    }

    /**
     * Save the settings
     *
     * @param context the [Context] to use
     * @param settings the [Settings] to save
     */
    fun save(context: Context, settings: Settings) {
        context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE).edit()
            .putString(THEME_MODE, settings.themeMode.name)
            .putString(QUIET_UNTIL, settings.quietUntil.toString())
            .putInt(NAG_INTERVAL_MINUTES, settings.nagIntervalMinutes)
            .putInt(SNOOZE_MINUTES, settings.snoozeMinutes)
            .putString(CUTOFF, settings.cutoff.toString())
            .apply()
    }

    /**
     * Record that the notification permission was asked for, and report whether it had been asked before
     *
     * @param context the [Context] to use
     * @return true the first time, false afterwards
     */
    fun firstNotificationPermissionAsk(context: Context): Boolean {
        val preferences = context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
        if (preferences.getBoolean(ASKED_NOTIFICATION_PERMISSION, false)) return false
        preferences.edit().putBoolean(ASKED_NOTIFICATION_PERMISSION, true).apply()
        return true
    }
}
