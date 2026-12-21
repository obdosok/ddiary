package com.ddiary.ui.full.home

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.rememberTextMeasurer
import com.ddiary.domain.glucose.DisplayUnit
import com.ddiary.ui.extension.ChartSlots
import com.ddiary.ui.extension.HomeTileSlots
import com.ddiary.ui.format.GlucoseFormatter
import com.ddiary.ui.full.R
import com.ddiary.ui.theme.DdiaryColors
import com.ddiary.ui.theme.DdiaryDimensions
import com.ddiary.ui.theme.DdiaryTypography
import kotlin.math.abs

/**
 * Assembles the Level B chart slots from [state] (UI spec 0014 section 2). `GlucoseReading`
 * carries no source trend today, so Level A never shows one and a source trend wins when it
 * arrives (docs/specs/ui/0014-level-b-basics.md #2).
 */
@Composable
fun rememberLevelBChartSlots(
    state: LevelBHomeState?,
    colors: RangeColors,
    formatter: GlucoseFormatter,
    unit: DisplayUnit,
    iob: HomeIobState? = null,
): ChartSlots {
    val iobTile = iob?.let { rememberIobTile(it) }
    if (state == null) return ChartSlots().withTiles(iobTile.tileSlots())
    val range = state.range
    val lowValue = formatter.formatValue(range.low, unit)
    val highValue = formatter.formatValue(range.high, unit)
    val rangeText = formatter.formatRange(range.low.mgDl, range.high.mgDl, unit, includeUnit = false)
    val rangeDescription = stringResource(
        R.string.full_tir_range_description,
        lowValue,
        highValue,
        formatter.formatUnit(unit),
    )
    val deltaText = state.trend?.let { trend ->
        formatter.formatDelta(trend.delta5MgDl, unit)
    }
    val deltaMagnitudeText = state.trend?.let { trend ->
        formatter.formatDelta(abs(trend.delta5MgDl), unit)
    }
    val textMeasurer = rememberTextMeasurer()
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    val themeColors = DdiaryColors.from(MaterialTheme.colorScheme)
    val labelStyle = remember(typography, themeColors) { typography.meta.copy(color = themeColors.glucoseUnit) }
    return ChartSlots(
        lineStyle = rangeLineStyle(range, colors),
        background = RangeBandLayer(
            range = range,
            colors = colors,
            lowLabel = lowValue,
            highLabel = highValue,
            textMeasurer = textMeasurer,
            labelStyle = labelStyle,
        ),
        headerTrailing = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                appTrend(state.trend, deltaText.orEmpty(), deltaMagnitudeText.orEmpty())
                rangeBadge(state.status, Modifier.padding(start = DdiaryDimensions.space2))
            }
        },
        headerDelta = { appTrendDelta(state.trend, deltaText.orEmpty()) },
        headerMeta = { appTrendMeta(state.trend) },
        extraTiles = {
            timeInRangeTile(
                tir = state.timeInRange,
                rangeText = rangeText,
                rangeDescription = rangeDescription,
            )
        },
    ).withTiles(iobTile.tileSlots())
}

private fun IobTile?.tileSlots() = HomeTileSlots(
    insulinLine = this?.line,
    insulinOnClick = this?.onClick,
    insulinOverlay = this?.overlay,
    foodLine = this?.cobLine,
)
