package com.ddiary.model

import com.ddiary.domain.meal.MealTexture

/**
 * Marks the carbs that take the rescue path of spec 0011 Behavior 14 (D407, docs/specs/0011-model.md). The
 * thresholds are a fixed safety boundary: never a parameter or a setting (D439).
 */
internal object RescueDetector {
    // evidence `hypothesis`: sugars share of a liquid rescue, spec 0011 Behavior 14 (docs/specs/0011-model.md).
    private const val LIQUID_SUGARS_SHARE = 0.8

    // evidence `research` (level 1 hypoglycaemia, research 0012 [1]): low threshold, spec 0011 Behavior 14.
    private const val LOW_MG_DL = 70.0

    // evidence `hypothesis`: fall rate over 15 min, spec 0011 Behavior 14 (docs/specs/0011-model.md).
    private const val FALL_MG_DL_PER_MIN = 2.0

    /** A liquid with at least 80 % sugars, or, with texture or sugars unknown, carbs logged in a low or a fast fall. */
    fun marks(carbsGrams: Double, texture: MealTexture?, sugarsShare: Double?, glucose: GlucoseAtMeal?): Boolean {
        val liquidSugar = texture == MealTexture.LIQUID && sugarsShare != null && sugarsShare >= LIQUID_SUGARS_SHARE
        val fall = glucose?.fallMgDlPerMin
        val lowOrFalling = glucose != null &&
            (glucose.mgDl < LOW_MG_DL || (fall != null && fall > FALL_MG_DL_PER_MIN))
        val glucoseArm = (texture == null || sugarsShare == null) && lowOrFalling
        return carbsGrams > 0.0 && (liquidSugar || glucoseArm)
    }
}
