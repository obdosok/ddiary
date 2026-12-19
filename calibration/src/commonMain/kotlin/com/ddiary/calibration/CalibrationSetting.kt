package com.ddiary.calibration

import kotlinx.coroutines.flow.Flow

/**
 * The user's switch for the meter correction (docs/specs/0010-calibration.md item 10). It is on by
 * default; its persistent store arrives with T10.43, so [CalibrationCoordinator] only observes it.
 */
interface CalibrationSetting {
    fun observeEnabled(): Flow<Boolean>
}
