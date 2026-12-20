package com.ddiary.forecast

/**
 * Policy `speed-class-v1` of spec 6.5: a meal with enough fat and protein is `SLOW`, any other meal, including one
 * without macros, is `FAST`. It maps a meal to a class only and never touches grams or amplitude.
 */
object SpeedClassPolicy {
    const val VERSION_ID = "speed-class-v1"

    // evidence `hypothesis`: unchecked until the backtest (research 0011, spec 6.5).
    private const val SLOW_FAT_PROTEIN_UNITS = 2.0

    // evidence `research`: energy factors of fat and protein, 1 unit = 100 kcal (research 0011, spec 6.5).
    private const val KCAL_PER_FAT_GRAM = 9.0
    private const val KCAL_PER_PROTEIN_GRAM = 4.0
    private const val KCAL_PER_UNIT = 100.0

    fun classify(fatGrams: Double?, proteinGrams: Double?): MealSpeedClass {
        require(fatGrams == null || (fatGrams.isFinite() && fatGrams >= 0.0)) {
            "fatGrams must be finite and not negative"
        }
        require(proteinGrams == null || (proteinGrams.isFinite() && proteinGrams >= 0.0)) {
            "proteinGrams must be finite and not negative"
        }
        if (fatGrams == null || proteinGrams == null) return MealSpeedClass.FAST
        val units = (KCAL_PER_FAT_GRAM * fatGrams + KCAL_PER_PROTEIN_GRAM * proteinGrams) / KCAL_PER_UNIT
        return if (units >= SLOW_FAT_PROTEIN_UNITS) MealSpeedClass.SLOW else MealSpeedClass.FAST
    }
}
