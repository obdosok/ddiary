package com.ddiary.ui.screen.composer

import com.ddiary.domain.glucose.DisplayUnit
import com.ddiary.domain.glucose.GlucoseValue
import com.ddiary.ui.screen.manualglucose.ManualGlucoseOutOfRangeConfirmation
import com.ddiary.ui.screen.manualglucose.ManualGlucoseValidationError

/**
 * Immutable state of the Glucose form inside the composer sheet; it holds only Kotlin/domain values
 * (docs/specs/ui/0001-manual-glucose.md, docs/specs/0006-ui-core.md).
 */
data class GlucoseFormUiState(
    val valueText: String,
    val validationError: ManualGlucoseValidationError?,
    val isSaving: Boolean,
    val saveErrorVisible: Boolean,
    val pendingOutOfRange: ManualGlucoseOutOfRangeConfirmation?,
    val displayUnit: DisplayUnit,
    val rangeText: String,
    val openingValueText: String = "",
    val openingValue: GlucoseValue? = null,
)
