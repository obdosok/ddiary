package com.ddiary.dataf

/**
 * The user's manual model inputs (docs/specs/0009-data-f.md item 3b); a null value means "not set".
 * [updatedAtMs] is null until the first write. The last three are the personal gastric emptying coefficients
 * R, R_L and L (docs/specs/0011-model.md Behavior 14), added by migration 3.
 */
data class ModelProfile(
    val bodyWeightKg: Double?,
    val manualIsfMgDlPerU: Double?,
    val manualCarbFactorMgDlPerG: Double?,
    val updatedAtMs: Long?,
    val manualPoolKcalPerHour: Double? = null,
    val manualLiquidKcalPerHour: Double? = null,
    val manualSolidLagMinutes: Double? = null,
)
