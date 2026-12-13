package com.ddiary.ui.screen.manualglucose

import com.ddiary.domain.glucose.DisplayUnit
import java.time.LocalDate
import java.time.LocalTime

/**
 * Immutable Manual Glucose screen state; it holds only Kotlin/domain values so the state holder stays
 * JVM-testable (docs/specs/0006-ui-core.md).
 */
data class ManualGlucoseUiState(
    val valueText: String,
    val selectedDate: LocalDate,
    val selectedTime: LocalTime,
    val validationError: ManualGlucoseValidationError?,
    val readings: ManualGlucoseListState,
    val isSaving: Boolean,
    val saveErrorVisible: Boolean,
    val pendingOutOfRange: ManualGlucoseOutOfRangeConfirmation?,
    val datePickerVisible: Boolean,
    val timePickerVisible: Boolean,
    val displayUnit: DisplayUnit,
)
