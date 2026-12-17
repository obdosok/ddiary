package com.ddiary.ui.screen.home

import com.ddiary.ui.format.GramsFormatter
import com.ddiary.ui.format.InsulinDoseFormatter
import com.ddiary.ui.screen.manualglucose.ManualGlucoseDisplay

/** Localized formatters and copy Home needs, built by the factory from resources. */
data class HomeDisplay(
    val glucose: ManualGlucoseDisplay,
    val insulinFormatter: InsulinDoseFormatter,
    val insulinUnitLabel: String,
    val insulinUnitTemplate: String,
    val basalCardTitleTemplate: String,
    val basalCardDueInTemplate: String,
    val basalCardOverdueTemplate: String,
    val ageMinutesTemplate: String,
    val ageHoursTemplate: String,
    val ageHoursMinutesTemplate: String,
    val rowMealCarbsTemplate: String,
    val rowCarbsNotSet: String,
    val sourceCompanion: String,
    val subtitleSeparator: String,
    val gramsFormatter: GramsFormatter,
)
