package com.ddiary.model

import com.ddiary.dataf.ModelProfile

/**
 * The parameters in force for the stored profile and, beside them, the defaults before manual priority
 * (spec 0011 Behavior 9). The ISF default comes from the logged doses, so the caller supplies it.
 */
internal fun resolveProfileParameters(
    stored: ModelProfile,
    isfDefault: ParameterValue<Double>?,
): Pair<ModelParameterSet, ModelParameterSet> {
    val defaults = ModelParameterSet(
        isf = isfDefault,
        carbFactor = CarbFactorDefaults.fromBodyWeight(stored.bodyWeightKg),
    )
    val manual = ManualParameters(
        isf = stored.manualIsfMgDlPerU,
        carbFactor = stored.manualCarbFactorMgDlPerG,
        poolKcalPerHour = stored.manualPoolKcalPerHour,
        liquidKcalPerHour = stored.manualLiquidKcalPerHour,
        lagMinutes = stored.manualSolidLagMinutes,
    )
    return ModelParameters.resolve(manual, defaults) to defaults
}
