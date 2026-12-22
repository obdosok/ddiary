package com.ddiary.ui.full.forecast

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest

@OptIn(ExperimentalCoroutinesApi::class)
class WhatIfSimulationLoopTest {
    private val live = forecastSuccess()

    private class GatedSimulator : WhatIfSimulator {
        val asked = mutableListOf<Double>()
        private val gates = mutableMapOf<Double, CompletableDeferred<Unit>>()

        fun gate(units: Double) = gates.getOrPut(units) { CompletableDeferred() }

        override suspend fun simulate(units: Double): ForecastUiState.Success {
            asked += units
            gate(units).await()
            return forecastSuccess(points = forecastPoints(mgDl = 100.0 - units))
        }
    }

    private fun curveOf(units: Double) = forecastSuccess(points = forecastPoints(mgDl = 100.0 - units))

    @Test
    fun theNewestStepGetsItsOwnSimulationWithoutCancellingTheRunningOne() = runTest {
        val steps = MutableStateFlow(1)
        val simulator = GatedSimulator()
        val published = mutableListOf<ForecastUiState.Success?>()
        val job = launch { runWhatIfSimulations(steps, live, simulator, { steps.value }, published::add) }
        advanceUntilIdle()
        steps.value = 2
        steps.value = 3
        advanceUntilIdle()
        assertEquals(listOf(0.5), simulator.asked, "the second step waits for the first")

        simulator.gate(0.5).complete(Unit)
        advanceUntilIdle()
        assertEquals(listOf(0.5, 1.5), simulator.asked, "the intermediate step is skipped, the newest is run")
        simulator.gate(1.5).complete(Unit)
        advanceUntilIdle()

        assertEquals(curveOf(0.5), published.first())
        assertEquals(curveOf(1.5), published.last(), "the curve at rest belongs to the shown step")
        job.cancel()
    }

    @Test
    fun aResultIsDroppedWhenTheStepWentBackToZero() = runTest {
        val steps = MutableStateFlow(4)
        val simulator = GatedSimulator()
        val published = mutableListOf<ForecastUiState.Success?>()
        val job = launch { runWhatIfSimulations(steps, live, simulator, { steps.value }, published::add) }
        advanceUntilIdle()

        steps.value = 0
        simulator.gate(2.0).complete(Unit)
        advanceUntilIdle()

        assertEquals(listOf<ForecastUiState.Success?>(live), published, "only the live curve is published at 0")
        job.cancel()
    }

    @Test
    fun withoutALiveForecastNothingIsSimulatedAndNoCurveIsKept() = runTest {
        val simulator = GatedSimulator()
        val published = mutableListOf<ForecastUiState.Success?>(curveOf(1.0))

        runWhatIfSimulations(MutableStateFlow(3), ForecastUiState.Stale(25), simulator, { 3 }, published::add)

        assertEquals(emptyList<Double>(), simulator.asked)
        assertNull(published.last())
    }
}
