package com.ddiary.calibration

/**
 * What decides a direct CGM slot's Level A write: the [lens] that turns the factory value into the shown
 * one and the [revisions] that order the writes. `DirectCgmPipeline` and `CalibrationCoordinator` must use
 * the same pair, so take it from `CalibrationCoordinator.calibration`.
 */
class SlotCalibration(val lens: CalibrationLens, val revisions: RevisionSource)
