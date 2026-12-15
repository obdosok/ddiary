package com.ddiary.domain.meal

import com.ddiary.domain.SourceId

/**
 * Stored meal record shared by manual and imported meals (docs/specs/0001-core-domain.md).
 * Totals and kcal are always computed from [components], never stored.
 */
data class MealRecord(
    val text: String,
    val components: List<MealComponent>,
    val reportedCarbsGrams: Double? = null,
    val carbsSource: CarbsSource? = null,
    val analysis: String? = null,
    val source: SourceId = SourceId.MANUAL,
) {
    init {
        if (source == SourceId.MANUAL) {
            require(components.isNotEmpty()) { "Manual meal requires at least one component" }
        }
        if (components.isEmpty()) {
            require(source != SourceId.MANUAL && reportedCarbsGrams == null && carbsSource == null) {
                "Only an imported meal without carbs may have no components"
            }
        }
        require(reportedCarbsGrams == null || (reportedCarbsGrams.isFinite() && reportedCarbsGrams >= 0.0)) {
            "Reported carbs must be null or finite and non-negative"
        }
        require(carbsSource == null || reportedCarbsGrams != null) {
            "Carbs source requires a reported carbs value"
        }
    }

    val isImported: Boolean
        get() = source != SourceId.MANUAL

    val totalMacros: Macronutrients
        get() = Macronutrients(
            carbsGrams = components.sumOf { it.totalMacros.carbsGrams },
            proteinGrams = components.sumOf { it.totalMacros.proteinGrams },
            fatGrams = components.sumOf { it.totalMacros.fatGrams },
        )

    /** Absent (`null`) when an imported meal has no components and no source-reported carbs, never `0 g`. */
    val carbsGrams: Double?
        get() = reportedCarbsGrams ?: if (components.isEmpty()) null else totalMacros.carbsGrams
}
