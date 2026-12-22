package com.ddiary.app.full

import android.content.Context
import android.content.SharedPreferences
import com.ddiary.domain.glucose.GlucoseValue
import com.ddiary.insights.AlertSettings
import com.ddiary.insights.AnalyticsPeriod
import com.ddiary.insights.LevelBSettingsStore
import com.ddiary.insights.TargetRange
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.withContext

private const val OFF = -1

/**
 * Android `SharedPreferences` implementation of the Level B settings port for the `full` app
 * (docs/specs/0007-insights.md section 1, D143). Bounds are stored as raw mg/dL bit patterns.
 */
internal class SharedPreferencesLevelBSettingsStore(
    private val preferences: SharedPreferences,
    // Called at most once per store instance when a stored alert value is out of range (spec 0007 section 6).
    private val onInvalidAlertSettings: () -> Unit = {},
) : LevelBSettingsStore {
    constructor(context: Context, onInvalidAlertSettings: () -> Unit = {}) : this(
        context.applicationContext.getSharedPreferences(FILE_NAME, Context.MODE_PRIVATE),
        onInvalidAlertSettings,
    )

    private val invalidAlertSettingsReported = AtomicBoolean(false)

    // One commit writes both keys and Android notifies once per key, so the flow emits the state, not the event.
    override fun observeTargetRange(): Flow<TargetRange?> = callbackFlow {
        fun current(): TargetRange? {
            if (!preferences.contains(KEY_LOW) || !preferences.contains(KEY_HIGH)) return null
            val low = storedGlucose(KEY_LOW)
            val high = storedGlucose(KEY_HIGH)
            return if (low == null || high == null) null else TargetRange.orNull(low, high)
        }
        trySend(current())
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == null || key == KEY_LOW || key == KEY_HIGH) {
                trySend(current())
            }
        }
        preferences.registerOnSharedPreferenceChangeListener(listener)
        awaitClose { preferences.unregisterOnSharedPreferenceChangeListener(listener) }
    }.distinctUntilChanged()

    private fun storedGlucose(key: String): GlucoseValue? {
        val raw = java.lang.Double.longBitsToDouble(preferences.getLong(key, 0L))
        return if (raw.isFinite() && raw > 0.0) GlucoseValue.fromMgDl(raw) else null
    }

    override suspend fun saveTargetRange(range: TargetRange) {
        withContext(Dispatchers.IO) {
            val editor = preferences.edit()
            editor.putLong(KEY_LOW, java.lang.Double.doubleToRawLongBits(range.low.mgDl))
            editor.putLong(KEY_HIGH, java.lang.Double.doubleToRawLongBits(range.high.mgDl))
            check(editor.commit()) { "Level B settings commit failed" }
        }
    }

    override fun observeAnalyticsPeriod(): Flow<AnalyticsPeriod?> = callbackFlow {
        fun current(): AnalyticsPeriod? {
            val days = preferences.getString(KEY_ANALYTICS_PERIOD_DAYS, null)?.toIntOrNull()
            return AnalyticsPeriod.entries.firstOrNull { it.days == days }
        }
        trySend(current())
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == null || key == KEY_ANALYTICS_PERIOD_DAYS) {
                trySend(current())
            }
        }
        preferences.registerOnSharedPreferenceChangeListener(listener)
        awaitClose { preferences.unregisterOnSharedPreferenceChangeListener(listener) }
    }.distinctUntilChanged()

    override suspend fun saveAnalyticsPeriod(period: AnalyticsPeriod) {
        withContext(Dispatchers.IO) {
            val editor = preferences.edit()
            editor.putString(KEY_ANALYTICS_PERIOD_DAYS, period.days.toString())
            check(editor.commit()) { "Level B settings commit failed" }
        }
    }

    // Every key is read on each change so the flow emits the state; missing keys read as the AlertSettings
    // defaults. A nullable "off" Int is stored as OFF (-1), never a valid minutes value (spec 0007 section 6).
    override fun observeAlertSettings(): Flow<AlertSettings> = callbackFlow {
        trySend(storedAlertSettings())
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == null || key.startsWith(ALERT_PREFIX)) {
                trySend(storedAlertSettings())
            }
        }
        preferences.registerOnSharedPreferenceChangeListener(listener)
        awaitClose { preferences.unregisterOnSharedPreferenceChangeListener(listener) }
    }.distinctUntilChanged()

    private fun storedAlertSettings(): AlertSettings {
        val defaults = AlertSettings()
        // An out-of-range stored value falls back to the defaults rather than failing the alert job, and is reported.
        return try {
            AlertSettings(
                lowEnabled = preferences.getBoolean(KEY_LOW_ENABLED, defaults.lowEnabled),
                highEnabled = preferences.getBoolean(KEY_HIGH_ENABLED, defaults.highEnabled),
                lowRealertMinutes = preferences.storedMinutes(KEY_LOW_REALERT, defaults.lowRealertMinutes),
                highRealertMinutes = preferences.storedMinutes(KEY_HIGH_REALERT, defaults.highRealertMinutes),
                highFirstAlertDelayMinutes = preferences.getInt(
                    KEY_HIGH_DELAY,
                    defaults.highFirstAlertDelayMinutes,
                ),
                // A stored off (-1) of the former no-data setting reads as the default.
                noDataMinutes = preferences.getInt(KEY_NO_DATA, defaults.noDataMinutes)
                    .takeIf { it != OFF } ?: defaults.noDataMinutes,
                vibrationOnly = preferences.getBoolean(KEY_VIBRATION_ONLY, defaults.vibrationOnly),
                rescuePauseMinutes = preferences.storedMinutes(KEY_RESCUE_PAUSE, defaults.rescuePauseMinutes),
                persistentLowMinutes = preferences.getInt(KEY_PERSISTENT_LOW, defaults.persistentLowMinutes),
            )
        } catch (_: IllegalArgumentException) {
            if (invalidAlertSettingsReported.compareAndSet(false, true)) onInvalidAlertSettings()
            defaults
        }
    }

    override suspend fun saveAlertSettings(settings: AlertSettings) {
        withContext(Dispatchers.IO) {
            val editor = preferences.edit()
            editor.putBoolean(KEY_LOW_ENABLED, settings.lowEnabled)
            editor.putBoolean(KEY_HIGH_ENABLED, settings.highEnabled)
            editor.putInt(KEY_LOW_REALERT, settings.lowRealertMinutes ?: OFF)
            editor.putInt(KEY_HIGH_REALERT, settings.highRealertMinutes ?: OFF)
            editor.putInt(KEY_HIGH_DELAY, settings.highFirstAlertDelayMinutes)
            editor.putInt(KEY_NO_DATA, settings.noDataMinutes)
            editor.putBoolean(KEY_VIBRATION_ONLY, settings.vibrationOnly)
            editor.putInt(KEY_RESCUE_PAUSE, settings.rescuePauseMinutes ?: OFF)
            editor.putInt(KEY_PERSISTENT_LOW, settings.persistentLowMinutes)
            check(editor.commit()) { "Level B settings commit failed" }
        }
    }

    private val dextroseWeight = SharedPreferencesDextroseWeight(preferences)

    override fun observeDextroseTabletGrams(): Flow<Double?> = dextroseWeight.observe()

    override suspend fun saveDextroseTabletGrams(grams: Double) = dextroseWeight.save(grams)

    private companion object {
        const val FILE_NAME = "level_b_settings"
        const val KEY_LOW = "target_low_mg_dl"
        const val KEY_HIGH = "target_high_mg_dl"
        const val KEY_ANALYTICS_PERIOD_DAYS = "analytics_period_days"
        const val ALERT_PREFIX = "alert_"
        const val KEY_LOW_ENABLED = "alert_low_enabled"
        const val KEY_HIGH_ENABLED = "alert_high_enabled"
        const val KEY_LOW_REALERT = "alert_low_realert_minutes"
        const val KEY_HIGH_REALERT = "alert_high_realert_minutes"
        const val KEY_HIGH_DELAY = "alert_high_first_delay_minutes"
        const val KEY_NO_DATA = "alert_no_data_minutes"
        const val KEY_VIBRATION_ONLY = "alert_vibration_only"
        const val KEY_RESCUE_PAUSE = "alert_rescue_pause_minutes"
        const val KEY_PERSISTENT_LOW = "alert_persistent_low_minutes"
    }
}

private fun SharedPreferences.storedMinutes(key: String, default: Int?): Int? {
    val stored = getInt(key, default ?: OFF)
    return if (stored == OFF) null else stored
}
