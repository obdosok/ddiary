package com.ddiary.ui.full.home

/** The IOB the Home Insulin tile shows (UI spec 0019 section 9); a null state is the loading tile with no line. */
sealed interface HomeIobState {
    data class Measured(val units: Double, val curve: IobCurveOrigin) : HomeIobState

    /** The snapshot failed: the tile says so and never shows 0. */
    data object Failed : HomeIobState
}
