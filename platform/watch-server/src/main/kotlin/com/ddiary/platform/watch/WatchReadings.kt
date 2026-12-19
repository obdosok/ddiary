package com.ddiary.platform.watch

import com.ddiary.diary.GlucoseReading
import com.ddiary.diary.GlucoseRepository
import com.ddiary.diary.SettingsRepository
import com.ddiary.domain.glucose.DisplayUnit
import kotlinx.coroutines.flow.Flow

/** The `:diary` reads the server needs, as one small port (spec 8.2 reads `:diary` ports only). */
interface WatchReadings {
    fun latest(): Flow<GlucoseReading?>

    /** Readings in `[fromUtcEpochMs, toUtcEpochMs)`, oldest first. */
    fun between(fromUtcEpochMs: Long, toUtcEpochMs: Long): Flow<List<GlucoseReading>>

    fun displayUnit(): Flow<DisplayUnit>

    companion object {
        fun from(glucose: GlucoseRepository, settings: SettingsRepository): WatchReadings = object : WatchReadings {
            override fun latest() = glucose.observeLatestReading()

            override fun between(fromUtcEpochMs: Long, toUtcEpochMs: Long) =
                glucose.observeReadingsBetween(fromUtcEpochMs, toUtcEpochMs)

            override fun displayUnit() = settings.observeDisplayUnit()
        }
    }
}
