package com.ddiary.ui.full.calibration

import kotlinx.coroutines.flow.Flow

/** What the calibration UI needs from the stack; the live adapter is in `:app-full`, tests use a fake. */
interface CalibrationPort {
    val model: Flow<CalibrationModel>

    /** Excludes or restores one fingerstick; the values it changed are recomputed. Throws when it cannot store. */
    suspend fun setExcluded(recordId: String, excluded: Boolean)

    /** The Settings switch; off removes the sensor's past corrections. Throws when it cannot store. */
    suspend fun setEnabled(enabled: Boolean)
}
