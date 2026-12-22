package com.ddiary.dataf

import kotlinx.coroutines.flow.Flow

/**
 * Model profile and manual insulin timings of the Level F database (docs/specs/0009-data-f.md item 3b).
 * Invalid values throw [IllegalArgumentException] before any write; storage failures throw
 * [LevelFStorageException]. A null setter argument clears that value.
 */
interface ModelProfileRepository {
    /** The profile, all null before the first write; emits again on every change. */
    fun observe(): Flow<ModelProfile>

    /** Sets the body weight; accepts 20..300 kg. */
    suspend fun setBodyWeight(kg: Double?)

    /** Sets the manual insulin sensitivity in mg/dL per unit; must be finite and positive. */
    suspend fun setManualIsf(mgDlPerU: Double?)

    /** Sets the manual carb factor in mg/dL per gram; must be finite and positive. */
    suspend fun setManualCarbFactor(mgDlPerG: Double?)

    /** Sets the manual solid pool emptying rate R in kcal per hour; must be finite and positive. */
    suspend fun setManualPoolKcalPerHour(kcalPerHour: Double?)

    /** Sets the manual liquid emptying rate R_L in kcal per hour; must be finite and positive. */
    suspend fun setManualLiquidKcalPerHour(kcalPerHour: Double?)

    /** Sets the manual solid lag L in minutes; must be finite and not negative. */
    suspend fun setManualSolidLagMinutes(minutes: Double?)

    /** The manual timings ordered by insulin id; emits again on every change. */
    fun observeManualTimings(): Flow<List<ManualInsulinTiming>>

    /** Stores the timing of [insulinId], replacing an earlier one; requires `0 < peak < duration / 2`. */
    suspend fun setManualTiming(insulinId: String, peakMinutes: Double, durationMinutes: Double)

    /** Removes the manual timing of [insulinId]; a missing one is a no-op. */
    suspend fun clearManualTiming(insulinId: String)
}
