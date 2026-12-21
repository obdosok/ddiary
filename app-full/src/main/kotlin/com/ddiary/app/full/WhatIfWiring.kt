package com.ddiary.app.full

import com.ddiary.ui.full.forecast.ForecastUiState
import com.ddiary.ui.full.forecast.WhatIfSimulator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The What-if strip's source: the provider's simulation, run off the main thread and mapped like the live forecast. */
internal fun ForecastProvider.whatIfSimulator(): WhatIfSimulator = WhatIfSimulator { units ->
    withContext(Dispatchers.Default) { simulate(units) }?.toForecastUiState() as? ForecastUiState.Success
}
