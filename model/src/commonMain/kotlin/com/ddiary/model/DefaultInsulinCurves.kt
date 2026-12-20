package com.ddiary.model

import com.ddiary.domain.insulin.InsulinCategory

/** Version 1 default curves per built-in catalog id (spec 0011 Behavior 5). */
object DefaultInsulinCurves {
    private const val DURATION_MINUTES = 360.0
    private const val ULTRA_RAPID_PEAK_MINUTES = 90.0
    private const val RAPID_PEAK_MINUTES = 105.0
    private val ultraRapidIds = setOf("fiasp", "lyumjev")

    fun forCatalogId(id: String, category: InsulinCategory): InsulinActionCurve {
        require(category == InsulinCategory.BOLUS) { "only bolus insulin has an action curve" }
        val peak = if (id in ultraRapidIds) ULTRA_RAPID_PEAK_MINUTES else RAPID_PEAK_MINUTES
        return ExponentialInsulinCurve(peak, DURATION_MINUTES, delayMinutes = 0.0)
    }
}
