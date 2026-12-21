package com.ddiary.ui.full.forecast

/** One forecast step in display-neutral mg/dL; no dose, timing or advice field exists (UI spec 0016). */
data class ForecastUiPoint(val timeMs: Long, val mgDl: Double, val lowMgDl: Double, val highMgDl: Double)
