package com.ddiary.ui.full.forecast

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.conflate

/**
 * Keeps the What-if curve of the slider's newest step (UI spec 0016 section 2): the steps are conflated, so one
 * simulation runs at a time, the running one is never cancelled by the next step, and the newest step always gets its
 * own run while the last curve stays until it is ready. A result is dropped when the slider is back at 0 meanwhile
 * ([currentStep]); at 0 the live forecast is published, and without a live forecast no curve is.
 */
internal suspend fun runWhatIfSimulations(
    steps: Flow<Int>,
    live: ForecastUiState,
    simulator: WhatIfSimulator,
    currentStep: () -> Int,
    publish: (ForecastUiState.Success?) -> Unit,
) {
    if (live !is ForecastUiState.Success) {
        publish(null)
        return
    }
    steps.conflate().collect { step ->
        if (step == 0) {
            publish(live)
        } else {
            val simulated = simulator.simulate(whatIfUnits(step))
            if (currentStep() != 0) publish(simulated)
        }
    }
}
