package com.ddiary.app.full

import android.content.Context
import android.content.SharedPreferences
import com.ddiary.calibration.CalibrationSetting
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.withContext

/** [CalibrationSetting] with a write side for the Settings → Sensor switch (UI spec 0011). */
internal interface MutableCalibrationSetting : CalibrationSetting {
    suspend fun set(enabled: Boolean)
}

/**
 * Persists the meter calibration switch in `SharedPreferences`; on by default
 * (docs/specs/0010-calibration.md item 10). The flow holds the stored value, so the coordinator and
 * the screen observe one source.
 */
internal class SharedPreferencesCalibrationSetting(
    private val preferences: SharedPreferences,
) : MutableCalibrationSetting {
    constructor(context: Context) : this(
        context.applicationContext.getSharedPreferences(FILE_NAME, Context.MODE_PRIVATE),
    )

    private val enabled = MutableStateFlow(preferences.getBoolean(KEY_ENABLED, true))

    override fun observeEnabled(): Flow<Boolean> = enabled

    override suspend fun set(enabled: Boolean) {
        withContext(Dispatchers.IO) {
            check(preferences.edit().putBoolean(KEY_ENABLED, enabled).commit()) { "Calibration setting commit failed" }
        }
        this.enabled.value = enabled
    }

    private companion object {
        const val FILE_NAME = "calibration_settings"
        const val KEY_ENABLED = "enabled"
    }
}
