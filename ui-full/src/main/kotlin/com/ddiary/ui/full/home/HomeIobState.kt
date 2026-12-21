package com.ddiary.ui.full.home

/**
 * The IOB and COB the Home Insulin and Food tiles show, from one model snapshot (UI spec 0019 section 9); a null
 * state is the loading tiles with no line.
 */
sealed interface HomeIobState {
    data class Measured(val units: Double, val curve: IobCurveOrigin, val cobGrams: Double) : HomeIobState

    /** The snapshot failed: both tiles say so and never show 0. */
    data object Failed : HomeIobState
}
