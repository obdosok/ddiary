package com.ddiary.model

object ModelParameters {
    val MANUAL_VERSION = ModelVersion("manual", 1)

    /** A manual value always wins over the default (spec 0011, Behavior 9). */
    fun resolve(manual: ManualParameters, defaults: ModelParameterSet): ModelParameterSet {
        val emptying = defaults.gastricEmptying
        return ModelParameterSet(
            isf = manual.isf?.let(::manualValue) ?: defaults.isf,
            carbFactor = manual.carbFactor?.let(::manualValue) ?: defaults.carbFactor,
            gastricEmptying = GastricEmptyingParameters(
                poolKcalPerHour = manual.poolKcalPerHour?.let(::manualValue) ?: emptying.poolKcalPerHour,
                liquidKcalPerHour = manual.liquidKcalPerHour?.let(::manualValue) ?: emptying.liquidKcalPerHour,
                lagMinutes = manual.lagMinutes?.let(::manualValue) ?: emptying.lagMinutes,
            ),
        )
    }

    private fun manualValue(value: Double) = ParameterValue(value, ParameterOrigin.MANUAL, MANUAL_VERSION)
}
