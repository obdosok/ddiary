package com.ddiary.ui.full.model

/**
 * Plain values of the screen; ISF and carb factor are in mg/dL, the UI converts to the display unit. The
 * emptying rows are kcal/h ([solidRate], [liquidRate]) and minutes ([solidLag]).
 */
data class ModelParametersModel(
    val bodyWeightKg: Double?,
    val isf: ResolvedValue?,
    val isfDefaultMgDl: Double?,
    val carbFactor: ResolvedValue?,
    val carbFactorDefaultMgDl: Double?,
    val timings: List<TimingRow>,
    val solidRate: CoefficientRow,
    val liquidRate: CoefficientRow,
    val solidLag: CoefficientRow,
)
