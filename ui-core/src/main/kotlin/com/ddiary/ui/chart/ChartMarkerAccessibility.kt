package com.ddiary.ui.chart

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.ddiary.domain.insulin.InsulinUnits
import com.ddiary.ui.R
import com.ddiary.ui.theme.DdiaryDimensions
import kotlin.math.roundToInt

private const val FRACTIONAL_PLURAL_COUNT = 2

/** One focusable TalkBack node per visible marker, after the chart node (UI spec 0006 section 7). */
@Composable
internal fun BoxScope.chartMarkerAccessibilityNodes(
    targets: List<ChartMarkerTarget>,
    geometry: ChartGeometry?,
    boxSize: IntSize,
    content: ChartCanvasState,
    onOpenRecord: (ChartRecordRef) -> Unit,
) {
    if (geometry == null) return
    val labels = chartEventLabels()
    val editLabel = stringResource(R.string.chart_marker_edit)
    val density = LocalDensity.current
    val gutters = rememberChartGutters(content)
    val nodeSizePx = with(density) { DdiaryDimensions.minTouchTarget.toPx() }.roundToInt()
    val halfPx = with(density) { CHART_MARKER_TOUCH_HALF_DP.dp.toPx() }
    for (target in targets) {
        val description = chartMarkerDescription(target, content, labels)
        val ref = chartMarkerRecordRef(target)
        val x = (gutters.left + target.x - halfPx).roundToInt()
            .coerceIn(0, (boxSize.width - nodeSizePx).coerceAtLeast(0))
        val y = (gutters.top + target.y - halfPx).roundToInt()
            .coerceIn(0, (boxSize.height - nodeSizePx).coerceAtLeast(0))
        val modifier = Modifier
            .offset { IntOffset(x, y) }
            .size(DdiaryDimensions.minTouchTarget)
            .semantics {
                contentDescription = description
                if (ref != null) {
                    onClick(label = editLabel) {
                        onOpenRecord(ref)
                        true
                    }
                }
            }
        Box(modifier = modifier)
    }
}

@Composable
private fun chartMarkerDescription(
    target: ChartMarkerTarget,
    content: ChartCanvasState,
    eventLabels: ChartEventLabels,
): String = when (target) {
    is ChartMarkerTarget.Activity -> chartActivityDescription(target.span.session, content, chartActivityLabels())
    is ChartMarkerTarget.Sleep -> chartSleepDescription(target.bar.session, content, chartSleepLabels())
    is ChartMarkerTarget.Event -> chartEventDescription(target.marker.event, content.formatting, eventLabels)
    is ChartMarkerTarget.Fingerstick -> chartMarkerFingerstickDescription(
        target.point,
        content.formatting,
        stringResource(R.string.chart_marker_fingerstick_description),
    )
    is ChartMarkerTarget.Edge -> {
        val res = if (target.edgeMarker.edge == ChartGeometry.Edge.BOTTOM) {
            R.string.chart_marker_lo_description
        } else {
            R.string.chart_marker_hi_description
        }
        stringResource(res)
    }
}

@Composable
private fun chartEventDescription(
    event: ChartEvent,
    formatting: ChartFormatting,
    eventLabels: ChartEventLabels,
): String {
    val time = chartMarkerTimeText(event.utcMs, event.offsetSeconds, formatting.locale)
    return when (event.kind) {
        ChartEventKind.BOLUS ->
            chartDoseDescription(event.dose, formatting, R.string.chart_marker_bolus_description, time)
        ChartEventKind.BASAL ->
            chartDoseDescription(event.dose, formatting, R.string.chart_marker_basal_description, time)
        ChartEventKind.MEAL -> {
            val mealLine = chartEventReadoutText(event, formatting, eventLabels) ?: time
            stringResource(R.string.chart_marker_meal_description, mealLine, time)
        }
    }
}

@Composable
private fun chartDoseDescription(
    dose: InsulinUnits?,
    formatting: ChartFormatting,
    templateRes: Int,
    time: String,
): String {
    if (dose == null) return time
    val units = pluralStringResource(
        R.plurals.chart_marker_units,
        chartInsulinPluralCount(dose),
        insulinDoseText(dose, formatting.locale),
    )
    return stringResource(templateRes, units, time)
}

internal fun chartInsulinPluralCount(dose: InsulinUnits): Int {
    val value = dose.units
    val whole = value.toInt()
    return if (value == whole.toDouble()) whole else FRACTIONAL_PLURAL_COUNT
}
