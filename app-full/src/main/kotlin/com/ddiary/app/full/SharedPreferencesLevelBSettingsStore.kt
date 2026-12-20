package com.ddiary.app.full

import android.content.Context
import android.content.SharedPreferences
import com.ddiary.domain.glucose.GlucoseValue
import com.ddiary.insights.AnalyticsPeriod
import com.ddiary.insights.LevelBSettingsStore
import com.ddiary.insights.TargetRange
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.withContext

/**
 * Android `SharedPreferences` implementation of the Level B settings port for the `full` app
 * (docs/specs/0007-insights.md section 1, D143). Bounds are stored as raw mg/dL bit patterns.
 */
internal class SharedPreferencesLevelBSettingsStore(
    private val preferences: SharedPreferences,
) : LevelBSettingsStore {
    constructor(context: Context) : this(
        context.applicationContext.getSharedPreferences(FILE_NAME, Context.MODE_PRIVATE),
    )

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

    private companion object {
        const val FILE_NAME = "level_b_settings"
        const val KEY_LOW = "target_low_mg_dl"
        const val KEY_HIGH = "target_high_mg_dl"
        const val KEY_ANALYTICS_PERIOD_DAYS = "analytics_period_days"
    }
}
