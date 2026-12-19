package com.ddiary.platform.background

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged

/**
 * The device settings of UI spec 0015 sections 2 and 4 (two switches, the Watch server switch and port,
 * the setup card's hidden day), kept here and not in the diary database: they only describe this phone's
 * background behaviour (private SharedPreferences, no health data).
 */
class BackgroundPreferences(private val prefs: SharedPreferences) {
    private val lockScreen = MutableStateFlow(prefs.getBoolean(KEY_LOCK_SCREEN, true))
    private val watchEnabled = MutableStateFlow(prefs.getBoolean(KEY_WATCH_ENABLED, false))
    private val watchPort = MutableStateFlow(readWatchPort())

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

    /** "Watch server" (spec 8.2, D218), off by default. */
    var watchServerEnabled: Boolean
        get() = watchEnabled.value
        set(value) {
            prefs.edit().putBoolean(KEY_WATCH_ENABLED, value).apply()
            watchEnabled.value = value
        }

    /** The watch server's port, [WATCH_PORT_RANGE] only. */
    var watchServerPort: Int
        get() = watchPort.value
        set(value) {
            require(value in WATCH_PORT_RANGE) { "Watch server port must be within $WATCH_PORT_RANGE" }
            prefs.edit().putInt(KEY_WATCH_PORT, value).apply()
            watchPort.value = value
        }

    /** The port to serve while the Watch server switch is on, `null` while it is off. */
    val watchServerPortUpdates: Flow<Int?> =
        combine(watchEnabled, watchPort) { enabled, port -> port.takeIf { enabled } }.distinctUntilChanged()

    private fun readWatchPort(): Int =
        prefs.getInt(KEY_WATCH_PORT, DEFAULT_WATCH_PORT).takeIf { it in WATCH_PORT_RANGE } ?: DEFAULT_WATCH_PORT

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
        private const val KEY_WATCH_ENABLED = "watch_server_enabled"
        private const val KEY_WATCH_PORT = "watch_server_port"
        const val DEFAULT_WATCH_PORT = 29863
        val WATCH_PORT_RANGE = 1024..65535

        fun create(context: Context): BackgroundPreferences =
            BackgroundPreferences(context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE))
    }
}
