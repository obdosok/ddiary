package com.ddiary.ui.full.model

/** Plain values of the screen; ISF and carb factor are in mg/dL, the UI converts to the display unit. */
data class ModelParametersModel(
    val bodyWeightKg: Double?,
    val isf: ResolvedValue?,
    val isfDefaultMgDl: Double?,
    val carbFactor: ResolvedValue?,
    val carbFactorDefaultMgDl: Double?,
    val timings: List<TimingRow>,
)
