package com.ddiary.domain.meal

import com.ddiary.domain.SourceId

/**
 * Stored meal record shared by manual and imported meals (docs/specs/0001-core-domain.md).
 * Totals and kcal are always computed, never stored: from the source-reported grams when all three
 * macros are reported, else from [components] when present. Components stay unscaled; component
 * totals multiply by [portionFactor], while source-reported grams are never multiplied.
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
    val portionFactor: Double = 1.0,
    val duration: MealDuration? = null,
) {
    init {
        if (source == SourceId.MANUAL) {
            require(components.isNotEmpty() || text.isNotBlank()) {
                "Manual meal requires a component or a non-blank text"
            }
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
        require(portionFactor.isFinite() && portionFactor > 0.0) {
            "Portion factor must be finite and positive, got $portionFactor"
        }
    }

    val isImported: Boolean
        get() = source != SourceId.MANUAL

    val totalMacros: Macronutrients
        get() = Macronutrients(
            carbsGrams = components.sumOf { it.totalMacros.carbsGrams } * portionFactor,
            proteinGrams = components.sumOf { it.totalMacros.proteinGrams } * portionFactor,
            fatGrams = components.sumOf { it.totalMacros.fatGrams } * portionFactor,
        )

    /** Absent (`null`) when an imported meal has no components and no source-reported carbs, never `0 g`. */
    val carbsGrams: Double?
        get() = reportedCarbsGrams ?: if (components.isEmpty()) null else totalMacros.carbsGrams

    /**
     * Consistent with [carbsGrams]: from the source-reported grams only when carbs, protein, and fat
     * are all reported, else from components when present, otherwise absent (`null`) (D147).
     */
    val kcal: Double?
        get() = when {
            reportedCarbsGrams != null && reportedProteinGrams != null && reportedFatGrams != null ->
                reportedCarbsGrams * Macronutrients.KCAL_PER_GRAM_CARBS +
                    reportedProteinGrams * Macronutrients.KCAL_PER_GRAM_PROTEIN +
                    reportedFatGrams * Macronutrients.KCAL_PER_GRAM_FAT
            components.isNotEmpty() -> totalMacros.kcal
            else -> null
        }

    private fun Double?.isValidReportedGrams(): Boolean = this == null || (isFinite() && this >= 0.0)
}
