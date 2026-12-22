package com.ddiary.app.full

import com.ddiary.insights.AlertSettings
import com.ddiary.insights.AnalyticsPeriod
import com.ddiary.insights.LevelBSettingsStore
import com.ddiary.insights.TargetRange
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow

internal class FakeLevelBSettingsStore : LevelBSettingsStore {
    private val range = MutableStateFlow<TargetRange?>(null)
    private val period = MutableStateFlow<AnalyticsPeriod?>(null)

    override fun observeTargetRange(): Flow<TargetRange?> = range

    override suspend fun saveTargetRange(range: TargetRange) {
        this.range.value = range
    }

    override fun observeAnalyticsPeriod(): Flow<AnalyticsPeriod?> = period

    override suspend fun saveAnalyticsPeriod(period: AnalyticsPeriod) {
        this.period.value = period
    }

    private val alertSettings = MutableStateFlow(AlertSettings())

    override fun observeAlertSettings(): Flow<AlertSettings> = alertSettings

    override suspend fun saveAlertSettings(settings: AlertSettings) {
        alertSettings.value = settings
    }

    private val dextroseGrams = MutableStateFlow<Double?>(null)

    override fun observeDextroseTabletGrams(): Flow<Double?> = dextroseGrams

    override suspend fun saveDextroseTabletGrams(grams: Double) {
        dextroseGrams.value = grams
    }
}
