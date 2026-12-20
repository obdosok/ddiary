package com.ddiary.ui.full.analytics

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.ddiary.domain.glucose.DisplayUnit
import com.ddiary.domain.glucose.GlucoseValue
import com.ddiary.insights.AGP_OUTER_PERCENTILE
import com.ddiary.insights.AmbulatoryGlucoseProfile
import com.ddiary.insights.PeriodMetrics
import com.ddiary.ui.format.GlucoseFormatter
import com.ddiary.ui.full.R
import com.ddiary.ui.theme.DdiaryColors
import com.ddiary.ui.theme.DdiaryDimensions
import com.ddiary.ui.theme.DdiaryTypography

private val CHART_HEIGHT = 220.dp
private val SWATCH_SIZE = 12.dp

private const val PERCENT_MAX = 100

/** AGP 24-hour chart with its legend; empty bins break the line and bands (UI spec 0008 section 2). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun agpChart(
    metrics: PeriodMetrics,
    unit: DisplayUnit,
    formatter: GlucoseFormatter,
    modifier: Modifier = Modifier,
) {
    val profile = metrics.agp
    val range = metrics.targetRange
    val colors = DdiaryColors.from(MaterialTheme.colorScheme)
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    val measurer = rememberTextMeasurer()
    val ink = colors.glucoseValue
    val style = AgpStyle(ink, colors.glucoseUnit, typography.meta.copy(color = colors.glucoseUnit))
    val description = agpDescription(profile, metrics.period.days, unit, formatter)
    Column(modifier, verticalArrangement = Arrangement.spacedBy(DdiaryDimensions.space2)) {
        Canvas(
            Modifier.fillMaxWidth().height(CHART_HEIGHT).clearAndSetSemantics { contentDescription = description },
        ) {
            drawAgp(profile.bins, AgpLabels(range, unit, formatter), measurer, style)
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(DdiaryDimensions.space3)) {
            legendItem(stringResource(R.string.analytics_agp_median), ink, 1f)
            legendItem(formattedString(R.string.analytics_agp_inner), ink, INNER_ALPHA)
            val outer = formattedString(
                R.string.analytics_agp_outer,
                AGP_OUTER_PERCENTILE,
                PERCENT_MAX - AGP_OUTER_PERCENTILE,
            )
            legendItem(outer, ink, OUTER_ALPHA)
            legendItem(stringResource(R.string.analytics_agp_target), colors.glucoseUnit, 1f)
        }
    }
}

@Composable
private fun agpDescription(
    profile: AmbulatoryGlucoseProfile,
    periodDays: Int,
    unit: DisplayUnit,
    formatter: GlucoseFormatter,
): String {
    val extremes = agpMedianExtremes(profile.bins) ?: return stringResource(R.string.analytics_agp_title)
    fun value(bin: Int): String {
        val median = requireNotNull(profile.bins[bin]) { "Bin $bin is empty" }.median
        return formatter.format(GlucoseValue.fromMgDl(median), unit)
    }
    return stringResource(
        R.string.analytics_agp_description,
        periodDays,
        value(extremes.first),
        agpBinTime(extremes.first),
        value(extremes.second),
        agpBinTime(extremes.second),
    )
}

@Composable
private fun legendItem(text: String, color: Color, alpha: Float) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(DdiaryDimensions.space1),
    ) {
        Box(Modifier.size(SWATCH_SIZE).background(color.copy(alpha = alpha)))
        Text(text = text, style = DdiaryTypography.from(MaterialTheme.typography).meta)
    }
}
