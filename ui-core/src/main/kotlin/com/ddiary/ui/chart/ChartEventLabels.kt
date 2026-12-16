package com.ddiary.ui.chart

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.ddiary.ui.R

/**
 * Localized templates for chart marker labels and readout event lines; supplied by the composable
 * from string resources so the pure marker and readout formatting stays JVM-testable.
 */
data class ChartEventLabels(
    val bolus: String,
    val basal: String,
    val doseUnit: String,
    val carbsUnit: String,
    val meal: String,
    val mealNoCarbs: String,
)

@Composable
internal fun chartEventLabels(): ChartEventLabels = ChartEventLabels(
    bolus = stringResource(R.string.chart_marker_bolus),
    basal = stringResource(R.string.chart_marker_basal),
    doseUnit = stringResource(R.string.unit_insulin_value),
    carbsUnit = stringResource(R.string.chart_marker_carbs),
    meal = stringResource(R.string.chart_marker_meal),
    mealNoCarbs = stringResource(R.string.chart_marker_meal_no_carbs),
)
