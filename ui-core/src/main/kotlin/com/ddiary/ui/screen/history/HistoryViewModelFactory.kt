package com.ddiary.ui.screen.history

import android.content.res.Resources
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.ddiary.domain.activity.ActivityIntensity
import com.ddiary.domain.activity.ActivityType
import com.ddiary.domain.glucose.DisplayUnit
import com.ddiary.ui.R
import com.ddiary.ui.format.GramsFormatter
import com.ddiary.ui.format.HistoryDateFormatter
import com.ddiary.ui.format.InsulinDoseFormatter
import com.ddiary.ui.screen.manualglucose.glucoseDisplay
import java.util.Locale

/** Builds the History state holder without referencing `com.ddiary.ui.R` from the app. */
fun historyViewModelFactory(
    resources: Resources,
    dependencies: HistoryDependencies,
    locale: Locale,
    displayUnit: DisplayUnit,
): ViewModelProvider.Factory {
    val display = HistoryDisplay(
        glucose = glucoseDisplay(resources, locale, displayUnit),
        insulinFormatter = InsulinDoseFormatter(locale),
        insulinUnitTemplate = resources.getString(R.string.unit_insulin_value),
        rowBolusTemplate = resources.getString(R.string.history_row_bolus),
        rowBasalTemplate = resources.getString(R.string.history_row_basal),
        siteNotSet = resources.getString(R.string.history_row_site_not_set),
        siteSideTemplate = resources.getString(R.string.history_row_site_side),
        siteAbdomen = resources.getString(R.string.insulin_site_abdomen),
        siteArm = resources.getString(R.string.insulin_site_arm),
        siteThigh = resources.getString(R.string.insulin_site_thigh),
        sideLeft = resources.getString(R.string.insulin_side_left).lowercase(locale),
        sideRight = resources.getString(R.string.insulin_side_right).lowercase(locale),
        sourceNfc = resources.getString(R.string.history_source_nfc),
        sourceCompanion = resources.getString(R.string.history_source_companion),
        airShot = resources.getString(R.string.history_row_air_shot),
        fingerstick = resources.getString(R.string.history_row_fingerstick),
        subtitleSeparator = resources.getString(R.string.history_row_subtitle_separator),
        searchTypeBolus = resources.getString(R.string.history_search_type_bolus),
        searchTypeBasal = resources.getString(R.string.history_search_type_basal),
        searchTypeInsulin = resources.getString(R.string.history_search_type_insulin),
        searchTypeGlucose = resources.getString(R.string.history_search_type_glucose),
        searchTypeFingerstick = resources.getString(R.string.history_search_type_fingerstick),
        searchTypeMeal = resources.getString(R.string.history_search_type_meal),
        rowMealCarbsTemplate = resources.getString(R.string.history_row_meal_carbs),
        rowCarbsNotSet = resources.getString(R.string.history_row_carbs_not_set),
        rowMealFactorTemplate = resources.getString(R.string.history_row_meal_factor),
        rowMealKcalTemplate = resources.getString(R.string.history_row_meal_kcal),
        gramsFormatter = GramsFormatter(locale),
        dayFormatter = HistoryDateFormatter(locale),
        activity = historyActivityDisplay(resources),
        photoThumbnails = dependencies.mealPhotoThumbnails,
    )
    return viewModelFactory {
        initializer {
            HistoryViewModel(
                observeHistory = dependencies.observeHistory,
                observations = HistoryObservations(
                    insulinCatalog = dependencies.observeInsulinCatalog,
                    injectionSites = dependencies.observeInjectionSites,
                ),
                idGenerator = dependencies.idGenerator,
                logger = dependencies.logger,
                clock = dependencies.clock,
                display = display,
            )
        }
    }
}

private fun historyActivityDisplay(resources: Resources) = HistoryActivityDisplay(
    types = mapOf(
        ActivityType.WALKING to resources.getString(R.string.activity_type_walking),
        ActivityType.RUNNING to resources.getString(R.string.activity_type_running),
        ActivityType.CYCLING to resources.getString(R.string.activity_type_cycling),
        ActivityType.SWIMMING to resources.getString(R.string.activity_type_swimming),
        ActivityType.STRENGTH to resources.getString(R.string.activity_type_strength),
        ActivityType.INTERVAL to resources.getString(R.string.activity_type_interval),
        ActivityType.OTHER to resources.getString(R.string.activity_type_other),
    ),
    intensities = mapOf(
        ActivityIntensity.LIGHT to resources.getString(R.string.activity_intensity_light),
        ActivityIntensity.MODERATE to resources.getString(R.string.activity_intensity_moderate),
        ActivityIntensity.VIGOROUS to resources.getString(R.string.activity_intensity_vigorous),
    ),
    durationTemplate = resources.getString(R.string.activity_duration_minutes),
    rowRangeTemplate = resources.getString(R.string.history_row_activity_range),
    detailRangeTemplate = resources.getString(R.string.chart_activity_range),
    detailIntensityTemplate = resources.getString(R.string.chart_activity_menu_intensity),
    detailSourceTemplate = resources.getString(R.string.chart_activity_menu_source),
    sourceManual = resources.getString(R.string.chart_activity_source_manual),
    sourceHealthConnect = resources.getString(R.string.source_health_connect_title),
)
