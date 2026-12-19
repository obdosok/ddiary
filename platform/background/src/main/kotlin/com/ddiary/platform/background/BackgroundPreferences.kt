package com.ddiary.platform.background

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * The device settings of UI spec 0015 sections 2 and 4 (two switches, the setup card's hidden day),
 * kept here and not in the diary database: they only describe this phone's background behaviour
 * (private SharedPreferences, no health data).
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

    /** Local epoch day the Home setup card was hidden on ("Not now" or "Set up", UI spec 0015 section 4). */
    var setupCardHiddenOnDay: Long?
        get() = if (prefs.contains(KEY_SETUP_HIDDEN_DAY)) prefs.getLong(KEY_SETUP_HIDDEN_DAY, 0L) else null
        set(value) {
            val edit = prefs.edit()
            if (value == null) edit.remove(KEY_SETUP_HIDDEN_DAY) else edit.putLong(KEY_SETUP_HIDDEN_DAY, value)
            edit.apply()
        }

    companion object {
        private const val FILE = "ddiary_background"
        private const val KEY_ENABLED = "enabled"
        private const val KEY_LOCK_SCREEN = "lock_screen"
        private const val KEY_SETUP_HIDDEN_DAY = "setup_card_hidden_day"

        fun create(context: Context): BackgroundPreferences =
            BackgroundPreferences(context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE))
    }
}
