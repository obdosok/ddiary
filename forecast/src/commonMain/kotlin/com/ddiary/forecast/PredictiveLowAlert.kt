package com.ddiary.forecast

/** Typed decision only; the text is `:app-full`'s. [gentle] is the night delivery hint. */
data class PredictiveLowAlert(val forecastMgDl: Double, val minutesToCrossing: Int, val gentle: Boolean)
