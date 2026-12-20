package com.ddiary.ui.full.forecast

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import kotlin.math.roundToInt

/** Largest hypothetical amount of the What-if slider; the same value `WhatIfSimulation` accepts (module spec 0012). */
const val WHAT_IF_MAX_UNITS = 10.0

/** The slider step. Still open until the owner tries it (T10.68), so it lives in this one place. */
const val WHAT_IF_STEP_UNITS = 0.5

/** Number of slider steps from 0 to [WHAT_IF_MAX_UNITS]. */
val WHAT_IF_STEPS: Int = (WHAT_IF_MAX_UNITS / WHAT_IF_STEP_UNITS).roundToInt()

/** The units a slider [step] stands for; 0 is the live forecast and the only start value. */
fun whatIfUnits(step: Int): Double = step.coerceIn(0, WHAT_IF_STEPS) * WHAT_IF_STEP_UNITS

/**
 * The What-if strip's in-memory state (UI spec 0016 section 5). It outlives a rotation, so the value stays while the
 * strip stays open, and it dies with the process, so a new process starts closed at 0. Nothing here is saved, and the
 * class has no store, repository or callback to one.
 */
class WhatIfViewModel : ViewModel() {
    var isOpen by mutableStateOf(false)
        private set
    var step by mutableIntStateOf(0)
        private set

    /** The simulated curve for the current [step]; cleared on close. */
    var simulated by mutableStateOf<ForecastUiState.Success?>(null)
        internal set

    /** Every open starts at 0: no remembered and no suggested value. */
    fun open() {
        step = 0
        simulated = null
        isOpen = true
    }

    fun close() {
        isOpen = false
        step = 0
        simulated = null
    }

    fun moveTo(newStep: Int) {
        step = newStep.coerceIn(0, WHAT_IF_STEPS)
    }
}
