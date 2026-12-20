package com.ddiary.ui.full.analytics

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import com.ddiary.domain.glucose.DisplayUnit
import com.ddiary.domain.glucose.GlucoseValue
import com.ddiary.insights.PeriodMetrics
import com.ddiary.ui.format.GlucoseFormatter
import com.ddiary.ui.full.R
import com.ddiary.ui.screen.home.statTile
import com.ddiary.ui.theme.DdiaryDimensions
import kotlin.math.roundToInt

private const val STACKED_FONT_SCALE = 1.5f

/** Mean, GMI and variability tiles; at a font scale of 1.5 or more they stack into one column. */
@Composable
internal fun analyticsTiles(
    metrics: PeriodMetrics,
    unit: DisplayUnit,
    formatter: GlucoseFormatter,
    modifier: Modifier = Modifier,
) {
    val locale = LocalConfiguration.current.locales[0]
    val noValue = stringResource(R.string.analytics_no_value)
    val mean = metrics.meanMgDl?.let { formatter.formatValue(GlucoseValue.fromMgDl(it), unit) } ?: noValue
    val gmiValue = metrics.gmiPercent?.let {
        stringResource(R.string.analytics_gmi_percent, gmiPercentText(it, locale))
    }
    val gmiMeta = metrics.gmiMmolPerMol?.let {
        stringResource(R.string.analytics_gmi_mmol_mol, it.roundToInt())
    }
    val cvValue = metrics.cvPercent?.let { stringResource(R.string.analytics_share, it.roundToInt()) }
    val cvMeta = stringResource(R.string.analytics_cv_meta)
    val cvGoal = formattedString(R.string.analytics_goal_cv)
    val tiles = listOf(
        TileText(stringResource(R.string.analytics_mean), mean, formatter.formatUnit(unit)),
        TileText(
            stringResource(R.string.analytics_gmi),
            gmiValue ?: noValue,
            if (gmiValue != null) gmiMeta else stringResource(R.string.analytics_gmi_needs_days),
        ),
        TileText(stringResource(R.string.analytics_cv), cvValue ?: noValue, "$cvMeta\n$cvGoal"),
    )
    val stacked = LocalDensity.current.fontScale >= STACKED_FONT_SCALE
    if (stacked) {
        Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(DdiaryDimensions.tileGap)) {
            tiles.forEach { tile(it) }
        }
    } else {
        Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(DdiaryDimensions.tileGap)) {
            tiles.forEach { tile(it, Modifier.weight(1f)) }
        }
    }
}

private data class TileText(val label: String, val value: String, val meta: String?)

@Composable
private fun tile(text: TileText, modifier: Modifier = Modifier) {
    statTile(
        label = text.label,
        valueText = text.value,
        secondaryText = text.meta,
        contentDescription = listOfNotNull(text.label, text.value, text.meta).joinToString(", "),
        modifier = modifier,
    )
}
