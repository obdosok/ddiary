package com.ddiary.ui.screen.history

import com.ddiary.ui.photo.MealPhotoThumbnailSource
import com.ddiary.ui.format.GramsFormatter
import com.ddiary.ui.format.HistoryDateFormatter
import com.ddiary.ui.format.InsulinDoseFormatter
import com.ddiary.ui.screen.manualglucose.ManualGlucoseDisplay

/** Localized formatters and copy History needs, built by the factory from resources. */
data class HistoryDisplay(
    val glucose: ManualGlucoseDisplay,
    val insulinFormatter: InsulinDoseFormatter,
    val insulinUnitTemplate: String,
    val rowBolusTemplate: String,
    val rowBasalTemplate: String,
    val siteNotSet: String,
    val siteSideTemplate: String,
    val siteAbdomen: String,
    val siteArm: String,
    val siteThigh: String,
    val sideLeft: String,
    val sideRight: String,
    val sourceNfc: String,
    val sourceCompanion: String,
    val airShot: String,
    val fingerstick: String,
    val subtitleSeparator: String,
    val searchTypeBolus: String,
    val searchTypeBasal: String,
    val searchTypeInsulin: String,
    val searchTypeGlucose: String,
    val searchTypeFingerstick: String,
    val searchTypeMeal: String,
    val rowMealCarbsTemplate: String,
    val rowCarbsNotSet: String,
    val rowMealFactorTemplate: String,
    val rowMealKcalTemplate: String,
    val gramsFormatter: GramsFormatter,
    val dayFormatter: HistoryDateFormatter,
    val activity: HistoryActivityDisplay,
    /** Previews of the meal cover photos on History rows; null where the app has no photo wiring. */
    val photoThumbnails: MealPhotoThumbnailSource? = null,
)
