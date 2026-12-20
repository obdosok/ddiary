package com.ddiary.dataf

/**
 * The user's manual model inputs (docs/specs/0009-data-f.md item 3b); a null value means "not set".
 * [updatedAtMs] is null until the first write.
 */
data class ModelProfile(
    val bodyWeightKg: Double?,
    val manualIsfMgDlPerU: Double?,
    val manualCarbFactorMgDlPerG: Double?,
    val updatedAtMs: Long?,
)
