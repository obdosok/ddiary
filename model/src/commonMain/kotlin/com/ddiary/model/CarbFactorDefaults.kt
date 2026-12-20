package com.ddiary.model

/** Default K_carb in mg/dL per g (spec 0011, Behavior 8). */
object CarbFactorDefaults {
    val VERSION = ModelVersion("carb-factor-default-weight", 1)
    const val MIN_WEIGHT_KG = 20.0
    const val MAX_WEIGHT_KG = 300.0
    private const val NUMERATOR = 274.0

    /** `274 / kg`; null without a body weight, [IllegalArgumentException] outside 20-300 kg. */
    fun fromBodyWeight(kg: Double?): ParameterValue<Double>? {
        if (kg == null) return null
        require(kg in MIN_WEIGHT_KG..MAX_WEIGHT_KG) { "body weight must be within 20-300 kg" }
        return ParameterValue(NUMERATOR / kg, ParameterOrigin.DEFAULT, VERSION)
    }
}
