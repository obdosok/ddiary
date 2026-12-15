package com.ddiary.ui.screen.home

import com.ddiary.ui.format.InsulinDoseFormatter
import com.ddiary.ui.screen.manualglucose.ManualGlucoseDisplay

/** Localized formatters and unit labels Home needs, built by the factory from resources. */
data class HomeDisplay(
    val glucose: ManualGlucoseDisplay,
    val insulinFormatter: InsulinDoseFormatter,
    val insulinUnitLabel: String,
)
