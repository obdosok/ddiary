package com.ddiary.ui.full.home

/** One forecast point in mg/dL with its band; `:ui-full` takes no `:forecast` dependency, the app maps into this. */
data class WatchForecastPoint(val timeMs: Long, val mgDl: Double, val lowMgDl: Double, val highMgDl: Double)
