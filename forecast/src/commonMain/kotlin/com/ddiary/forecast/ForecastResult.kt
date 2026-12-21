package com.ddiary.forecast

import com.ddiary.model.ModelVersion

/** No field for a dose, a dose time, an action or a "best" scenario, ever (module spec 0012 rule 2, ADR 0014). */
data class ForecastResult(
    val points: List<ForecastPoint>,
    val modelId: String,
    val modelVersion: Int,
    val parameterVersions: List<ModelVersion>,
    val health: ForecastHealth,
    val lowConfidenceFromMinutes: Int?,
    val basis: ForecastBasis,
) {
    init {
        require(points.zipWithNext().all { (a, b) -> a.timeMs < b.timeMs }) { "points must be strictly ascending" }
        require(health == ForecastHealth.OK || points.isEmpty()) { "only an OK result carries points" }
        require(modelId.isNotBlank()) { "modelId must not be blank" }
        require(modelVersion >= 1) { "modelVersion must be at least 1" }
        require(lowConfidenceFromMinutes == null || lowConfidenceFromMinutes > 0) {
            "lowConfidenceFromMinutes must be positive"
        }
    }
}
