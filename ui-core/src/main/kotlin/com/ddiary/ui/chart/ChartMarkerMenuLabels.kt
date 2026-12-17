package com.ddiary.ui.chart

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.ddiary.ui.R

/** Localized marker-menu line templates (UI spec 0006 sections 4 and 6). */
internal data class ChartMarkerMenuLabels(
    val bolus: String,
    val basal: String,
    val meal: String,
    val fingerstick: String,
)

@Composable
internal fun chartMarkerMenuLabels(): ChartMarkerMenuLabels = ChartMarkerMenuLabels(
    bolus = stringResource(R.string.chart_marker_menu_bolus),
    basal = stringResource(R.string.chart_marker_menu_basal),
    meal = stringResource(R.string.chart_marker_menu_meal),
    fingerstick = stringResource(R.string.chart_marker_menu_fingerstick),
)
