package com.ddiary.ui.full.calibration

import kotlin.math.abs

private const val CALIBRATED_FROM_MG_DL = 1.0

/** Live state of the meter calibration the card, the list and the Settings switch read (UI spec 0011). */
data class CalibrationModel(
    val enabled: Boolean = true,
    val correction: CorrectionNow? = null,
    val fingersticks: List<FingerstickRow> = emptyList(),
) {
    /** The header's "calibrated" label applies while the correction now is at least 1 mg/dL either way. */
    val calibrated: Boolean
        get() = enabled && correction != null && abs(correction.offsetMgDl) >= CALIBRATED_FROM_MG_DL
}
