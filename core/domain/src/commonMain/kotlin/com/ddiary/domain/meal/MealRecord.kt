package com.ddiary.domain.meal

import com.ddiary.domain.SourceId

/**
 * Stored meal record shared by manual and imported meals (docs/specs/0001-core-domain.md).
 * Totals and kcal are always computed, never stored: from [components] when present, or from the
 * source-reported grams for a component-less imported meal when all three macros are reported.
 */
data class MealRecord(
    val text: String,
    val components: List<MealComponent>,
    val reportedCarbsGrams: Double? = null,
    val reportedProteinGrams: Double? = null,
    val reportedFatGrams: Double? = null,
    val carbsSource: CarbsSource? = null,
    val analysis: String? = null,
    val source: SourceId = SourceId.MANUAL,
) {
    init {
        if (source == SourceId.MANUAL) {
            require(components.isNotEmpty()) { "Manual meal requires at least one component" }
        }
        require(reportedCarbsGrams.isValidReportedGrams()) {
            "Reported carbs must be null or finite and non-negative"
        }
        require(reportedProteinGrams.isValidReportedGrams()) {
            "Reported protein must be null or finite and non-negative"
        }
        require(reportedFatGrams.isValidReportedGrams()) {
            "Reported fat must be null or finite and non-negative"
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

    /**
     * Computed from components when present; for a component-less imported meal only when carbs,
     * protein, and fat are all reported, otherwise absent (`null`) (D147).
     */
    val kcal: Double?
        get() = when {
            components.isNotEmpty() -> totalMacros.kcal
            reportedCarbsGrams != null && reportedProteinGrams != null && reportedFatGrams != null ->
                reportedCarbsGrams * Macronutrients.KCAL_PER_GRAM_CARBS +
                    reportedProteinGrams * Macronutrients.KCAL_PER_GRAM_PROTEIN +
                    reportedFatGrams * Macronutrients.KCAL_PER_GRAM_FAT
            else -> null
        }

    private fun Double?.isValidReportedGrams(): Boolean = this == null || (isFinite() && this >= 0.0)
}
