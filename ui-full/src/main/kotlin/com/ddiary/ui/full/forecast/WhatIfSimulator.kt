package com.ddiary.ui.full.forecast

/** Runs one simulation for [units] and maps it to chart state; `null` while there is no live forecast to start from. */
fun interface WhatIfSimulator {
    suspend fun simulate(units: Double): ForecastUiState.Success?
}
