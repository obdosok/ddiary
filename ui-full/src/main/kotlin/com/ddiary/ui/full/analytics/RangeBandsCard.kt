package com.ddiary.ui.full.analytics

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.ddiary.domain.glucose.DisplayUnit
import com.ddiary.domain.glucose.GlucoseValue
import com.ddiary.insights.PeriodMetrics
import com.ddiary.insights.TargetRange
import com.ddiary.ui.format.GlucoseFormatter
import com.ddiary.ui.full.R
import com.ddiary.ui.full.home.RangeColors
import com.ddiary.ui.full.home.rememberRangeColors
import com.ddiary.ui.theme.DdiaryColors
import com.ddiary.ui.theme.DdiaryDimensions
import com.ddiary.ui.theme.DdiaryTypography

private val BAR_WIDTH = 26.dp
private val BAR_MIN_HEIGHT = 200.dp
private val SEGMENT_MIN_HEIGHT = 4.dp
private val SEGMENT_GAP = 2.dp
private val BAR_CORNER = 8.dp

/**
 * "Time in ranges" card: stacked bar, five rows with name, range and share, and the consensus
 * goals as grey reference text (UI spec 0008 section 2). Goals never carry pass or fail colour.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun rangeBandsCard(
    metrics: PeriodMetrics,
    unit: DisplayUnit,
    formatter: GlucoseFormatter,
    modifier: Modifier = Modifier,
) {
    val colors = DdiaryColors.from(MaterialTheme.colorScheme)
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    val range = metrics.targetRange
    val shares = metrics.bandShares()
    val consensus = range.isConsensusRange()
    val context = BandContext(range, unit, formatter, formatter.formatUnit(unit), consensus)
    analyticsCard(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(DdiaryDimensions.space4),
            verticalArrangement = Arrangement.spacedBy(DdiaryDimensions.space3),
        ) {
            Text(
                text = stringResource(R.string.analytics_bands_title, context.unitText),
                style = typography.meta,
                color = colors.glucoseUnit,
            )
            Row(
                modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(DdiaryDimensions.space3),
            ) {
                stackedBar(shares, modifier = Modifier.width(BAR_WIDTH).fillMaxHeight())
                Column(
                    modifier = Modifier.weight(1f).heightIn(min = BAR_MIN_HEIGHT),
                    verticalArrangement = Arrangement.SpaceBetween,
                ) {
                    Band.entries.forEach { band ->
                        bandRow(band, shares.getValue(band), context)
                    }
                }
            }
        }
    }
}

private data class BandContext(
    val range: TargetRange,
    val unit: DisplayUnit,
    val formatter: GlucoseFormatter,
    val unitText: String,
    val consensus: Boolean,
)

@Composable
private fun stackedBar(shares: Map<Band, Double>, modifier: Modifier = Modifier) {
    val colors = bandSegmentColors(rememberRangeColors(), MaterialTheme.colorScheme.surface)
    Canvas(modifier = modifier.clip(RoundedCornerShape(BAR_CORNER))) {
        val gap = SEGMENT_GAP.toPx()
        val ordered = Band.entries.map { shares.getValue(it) }
        val drawn = ordered.count { it > 0.0 }
        val available = size.height - gap * (drawn - 1).coerceAtLeast(0)
        val heights = barSegmentHeights(ordered, available, SEGMENT_MIN_HEIGHT.toPx())
        var top = 0f
        Band.entries.forEachIndexed { index, band ->
            if (heights[index] > 0f) {
                drawRect(colors.getValue(band), Offset(0f, top), Size(size.width, heights[index]))
                top += heights[index] + gap
            }
        }
    }
}

/**
 * Segment colours from the shared Level B range colours (design system 2.1, 2.3); in range is
 * tinted over the card [surface] so a full-strength block does not hide the small ends (D371).
 */
internal fun bandSegmentColors(range: RangeColors, surface: Color): Map<Band, Color> = mapOf(
    Band.VERY_HIGH to range.high,
    Band.HIGH to range.high.copy(alpha = HIGH_ALPHA),
    Band.IN_RANGE to range.inTarget.copy(alpha = IN_RANGE_ALPHA).compositeOver(surface),
    Band.LOW to range.low.copy(alpha = HIGH_ALPHA),
    Band.VERY_LOW to range.low,
)

private const val HIGH_ALPHA = 0.55f
private const val IN_RANGE_ALPHA = 0.30f

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun bandRow(band: Band, share: Double, context: BandContext) {
    val colors = DdiaryColors.from(MaterialTheme.colorScheme)
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    val name = stringResource(band.nameRes)
    val rangeText = bandRangeText(band, context)
    val shareText = if (isUnderOnePercent(share)) {
        formattedString(R.string.analytics_share_under_one)
    } else {
        stringResource(R.string.analytics_share, roundedPercent(share))
    }
    val goal = goalRes(band, context.consensus)?.let { formattedString(it) }
    val spoken = stringResource(
        R.string.analytics_band_description,
        name,
        "$rangeText ${context.unitText}",
        listOfNotNull(shareText, goal).joinToString(", "),
    )
    FlowRow(
        modifier = Modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = spoken },
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalArrangement = Arrangement.Center,
    ) {
        Column {
            Text(text = name, style = typography.body)
            Text(text = rangeText, style = typography.meta, color = colors.glucoseUnit)
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(text = shareText, style = typography.body, textAlign = TextAlign.End)
            if (goal != null) Text(text = goal, style = typography.meta, color = colors.glucoseUnit)
        }
    }
}

@Composable
private fun bandRangeText(band: Band, context: BandContext): String {
    val (range, unit, formatter) = context
    fun value(mgDl: Double) = formatter.formatValue(GlucoseValue.fromMgDl(mgDl), unit)
    return when (band) {
        Band.VERY_HIGH -> stringResource(R.string.analytics_band_above, value(VERY_HIGH_MG_DL))
        Band.HIGH -> stringResource(R.string.analytics_band_above, formatter.formatValue(range.high, unit))
        Band.IN_RANGE -> stringResource(
            R.string.analytics_band_between,
            formatter.formatValue(range.low, unit),
            formatter.formatValue(range.high, unit),
        )
        Band.LOW -> stringResource(R.string.analytics_band_below, formatter.formatValue(range.low, unit))
        Band.VERY_LOW -> stringResource(R.string.analytics_band_below, value(VERY_LOW_MG_DL))
    }
}
