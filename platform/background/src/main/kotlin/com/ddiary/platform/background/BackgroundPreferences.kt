package com.ddiary.platform.background

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * The two device settings of UI spec 0015 section 2, kept here and not in the diary database: they
 * only describe this phone's background behaviour (private SharedPreferences, no health data).
 */
class BackgroundPreferences(private val prefs: SharedPreferences) {
    private val lockScreen = MutableStateFlow(prefs.getBoolean(KEY_LOCK_SCREEN, true))

    /** "Background updates", on by default. */
    var isEnabled: Boolean
        get() = prefs.getBoolean(KEY_ENABLED, true)
        set(value) = prefs.edit().putBoolean(KEY_ENABLED, value).apply()

    /** "Show glucose on the lock screen", on by default. */
    var showOnLockScreen: Boolean
        get() = lockScreen.value
        set(value) {
            prefs.edit().putBoolean(KEY_LOCK_SCREEN, value).apply()
            lockScreen.value = value
        }

    val showOnLockScreenUpdates: Flow<Boolean> = lockScreen.asStateFlow()

    companion object {
        private const val FILE = "ddiary_background"
        private const val KEY_ENABLED = "enabled"
        private const val KEY_LOCK_SCREEN = "lock_screen"

        fun create(context: Context): BackgroundPreferences =
            BackgroundPreferences(context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE))
    }
}
