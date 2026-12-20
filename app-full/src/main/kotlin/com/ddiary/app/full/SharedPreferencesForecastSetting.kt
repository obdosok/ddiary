package com.ddiary.app.full

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** The Forecast chip choice, remembered across restarts; on by default (UI spec 0016 section 2). */
internal class SharedPreferencesForecastSetting(private val preferences: SharedPreferences) {
    constructor(context: Context) : this(
        context.applicationContext.getSharedPreferences(FILE_NAME, Context.MODE_PRIVATE),
    )

    private val state = MutableStateFlow(preferences.getBoolean(KEY_ENABLED, true))

    val enabled: StateFlow<Boolean> = state

    fun set(enabled: Boolean) {
        preferences.edit().putBoolean(KEY_ENABLED, enabled).apply()
        state.value = enabled
    }

    private companion object {
        const val FILE_NAME = "forecast_settings"
        const val KEY_ENABLED = "overlay_enabled"
    }
}
