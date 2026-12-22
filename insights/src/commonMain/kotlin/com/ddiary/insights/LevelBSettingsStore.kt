package com.ddiary.insights

import kotlinx.coroutines.flow.Flow

/**
 * Level B settings port; Level B values stay out of `:core:data` (ADR 0003), and `:app-full`
 * implements this with SharedPreferences (docs/specs/0007-insights.md §1, D143). New settings are appended at the end
 * (D322). A `null` target range means the user never set one.
 */
interface LevelBSettingsStore {
    fun observeTargetRange(): Flow<TargetRange?>

    suspend fun saveTargetRange(range: TargetRange)

    /** A `null` period means the user never chose one (default [AnalyticsPeriod.DEFAULT]). */
    fun observeAnalyticsPeriod(): Flow<AnalyticsPeriod?>

    suspend fun saveAnalyticsPeriod(period: AnalyticsPeriod)

    /** Emits [AlertSettings] defaults while nothing is stored. */
    fun observeAlertSettings(): Flow<AlertSettings>

    suspend fun saveAlertSettings(settings: AlertSettings)

    /** Grams of dextrose in one tablet (UI spec 0014); `null` until the user enters it, there is no default. */
    fun observeDextroseTabletGrams(): Flow<Double?>

    suspend fun saveDextroseTabletGrams(grams: Double)
}
