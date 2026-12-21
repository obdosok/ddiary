package com.ddiary.ui.full.home

/** The IOB and COB of the Home tiles (UI spec 0019 section 9); a null state is the loading tile with no line. */
sealed interface HomeIobState {
    data class Measured(val units: Double, val curve: IobCurveOrigin, val cobGrams: Double) : HomeIobState

    /** The snapshot failed: the tile says so and never shows 0 for IOB or COB. */
    data object Failed : HomeIobState
}
