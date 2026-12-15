package com.ddiary.ui.screen.settings

import com.ddiary.domain.insulin.InsulinCatalogEntry
import com.ddiary.ui.screen.composer.InsulinValidationError
import java.time.LocalTime

/** Immutable state of the basal schedule screen; only Kotlin/domain values so it stays JVM-testable. */
data class BasalScheduleUiState(
    val frequency: BasalFrequency = BasalFrequency.OFF,
    val firstTime: LocalTime? = null,
    val secondTime: LocalTime? = null,
    val firstDoseText: String = "",
    val secondDoseText: String = "",
    val insulinId: String? = null,
    val basalInsulins: List<InsulinCatalogEntry> = emptyList(),
    val firstDoseError: InsulinValidationError? = null,
    val secondDoseError: InsulinValidationError? = null,
    val timesTooClose: Boolean = false,
    val isLoaded: Boolean = false,
    val isValid: Boolean = true,
    val timePickerDose: Int? = null,
    val insulinPickerVisible: Boolean = false,
    val isSaving: Boolean = false,
    val saveError: Boolean = false,
    val discardDialogVisible: Boolean = false,
) {
    fun timeFor(dose: Int): LocalTime? = if (dose == 1) firstTime else secondTime
}
