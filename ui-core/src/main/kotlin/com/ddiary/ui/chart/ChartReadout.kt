package com.ddiary.ui.chart

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.ddiary.domain.glucose.GlucosePlausibilityStatus
import com.ddiary.ui.R
import com.ddiary.ui.theme.DdiaryColors
import com.ddiary.ui.theme.DdiaryDimensions
import com.ddiary.ui.theme.DdiaryTypography
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

internal const val CROSSHAIR_WIDTH_DP = 1
internal const val READOUT_GAP_DP = 4

private const val MILLIS_PER_MINUTE = 60_000L
private const val READOUT_EVENT_WINDOW_MINUTES = 15L
private const val READOUT_EVENT_WINDOW_MS = READOUT_EVENT_WINDOW_MINUTES * MILLIS_PER_MINUTE

internal data class ChartReadoutSnapshot(
    val point: ChartPoint,
    val x: Float,
    val timeText: String,
    val valueText: String,
    val events: List<ChartEvent> = emptyList(),
    val eventTexts: List<String> = emptyList(),
)

internal data class ChartReadoutLabels(
    val lo: String,
    val hi: String,
    val eventLabels: ChartEventLabels? = null,
)

/**
 * Touch-and-hold readout (UI spec 0006 section 2): snaps to the nearest visible reading and shows
 * its own-offset time and value through the display formatter; hidden by default. Marker taps use
 * the same gesture pipeline: meals show their text and carbs here, and a multi-marker tap opens
 * the marker menu. When layered over the canvas, pass the same [navigation] and [onOpenRecord]
 * callbacks so the one gesture pipeline keeps pan, zoom, and taps active under the readout.
 */
@Composable
fun chartReadout(
    content: ChartCanvasState,
    modifier: Modifier = Modifier,
    navigation: ChartNavigationCallbacks = ChartNavigationCallbacks(),
    onOpenRecord: (ChartRecordRef) -> Unit = {},
    activity: ChartActivityCallbacks = ChartActivityCallbacks(),
) {
    val colors = DdiaryColors.from(MaterialTheme.colorScheme)
    val density = LocalDensity.current
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }
    val gutters = rememberChartGutters(canvasSize, content)
    val geometry = remember(canvasSize, gutters, content) { chartGeometry(canvasSize, gutters, content) }
    var snapshot by remember { mutableStateOf<ChartReadoutSnapshot?>(null) }
    val loLabel = stringResource(R.string.chart_lo)
    val hiLabel = stringResource(R.string.chart_hi)
    val eventLabels = chartEventLabels()
    val markerTap = remember { ChartMarkerTapController() }
    val onTap = rememberChartMarkerTapHandler(content, geometry, gutters, markerTap, onOpenRecord)
    val readoutGestures = geometry?.let { currentGeometry ->
        fun update(offset: Offset) {
            snapshot = chartReadoutAt(
                xInPlot = offset.x - gutters.left,
                geometry = currentGeometry,
                formatting = content.formatting,
                labels = ChartReadoutLabels(lo = loLabel, hi = hiLabel, eventLabels = eventLabels),
                events = content.events,
            )
        }
        ChartReadoutGestures(
            onStart = { offset -> markerTap.clearMeal(); update(offset) },
            onMove = { offset -> update(offset) },
            onEnd = { snapshot = null },
        )
    }
    val gestureModifier = rememberChartPanZoomModifier(
        viewport = content.viewport,
        gutters = gutters,
        size = canvasSize,
        callbacks = navigation,
        gestures = ChartTapGestures(readout = readoutGestures, onTap = onTap),
    )
    val gapPx = with(density) { READOUT_GAP_DP.dp.toPx() }
    Box(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = CHART_MIN_HEIGHT_DP.dp)
            .defaultMinSize(minHeight = CHART_MIN_HEIGHT_DP.dp)
            .onSizeChanged { canvasSize = it }
            .then(gestureModifier),
    ) {
        Canvas(modifier = Modifier.matchParentSize()) {
            val currentGeometry = geometry ?: return@Canvas
            val current = snapshot ?: return@Canvas
            val x = gutters.left + current.x
            drawLine(
                color = colors.glucoseUnit,
                start = Offset(x, gutters.top),
                end = Offset(x, gutters.top + currentGeometry.size.height),
                strokeWidth = CROSSHAIR_WIDTH_DP.dp.toPx(),
            )
        }
        snapshot?.let { current ->
            chartReadoutLabel(
                current = current,
                gutters = gutters,
                chartWidthPx = canvasSize.width,
                gapPx = gapPx,
                locale = content.formatting.locale,
            )
        }
        chartMealReadoutOverlay(markerTap.mealEvent, content, geometry, gutters, canvasSize)
    }
    chartReadoutDialogs(markerTap, content, onOpenRecord, activity)
}

@Composable
private fun chartReadoutDialogs(
    markerTap: ChartMarkerTapController,
    content: ChartCanvasState,
    onOpenRecord: (ChartRecordRef) -> Unit,
    activity: ChartActivityCallbacks,
) {
    chartMarkerMenuHost(markerTap, content, onOpenRecord)
    chartActivityMenuHost(markerTap, content, activity)
}

@Composable
private fun chartReadoutLabel(
    current: ChartReadoutSnapshot,
    gutters: ChartGutters,
    chartWidthPx: Int,
    gapPx: Float,
    locale: Locale,
) {
    val colors = DdiaryColors.from(MaterialTheme.colorScheme)
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    var labelWidthPx by remember { mutableStateOf(0) }
    val labelX = chartReadoutLabelX(
        anchorX = gutters.left + current.x,
        gapPx = gapPx,
        labelWidthPx = labelWidthPx,
        chartWidthPx = chartWidthPx,
    )
    val labelY = gutters.top.roundToInt().coerceAtLeast(0)
    val template = stringResource(R.string.chart_readout)
    Text(
        text = chartReadoutText(
            template = template,
            timeText = current.timeText,
            valueText = current.valueText,
            eventTexts = current.eventTexts,
            locale = locale,
        ),
        style = typography.label,
        color = colors.glucoseValue,
        modifier = Modifier
            .onSizeChanged { labelWidthPx = it.width }
            .offset { IntOffset(labelX, labelY) }
            .background(MaterialTheme.colorScheme.surface)
            .padding(DdiaryDimensions.space1),
    )
}

@Composable
internal fun chartReadoutBubble(
    text: String,
    anchorX: Float,
    gutters: ChartGutters,
    chartWidthPx: Int,
    gapPx: Float,
) {
    val colors = DdiaryColors.from(MaterialTheme.colorScheme)
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    var labelWidthPx by remember { mutableStateOf(0) }
    val labelX = chartReadoutLabelX(
        anchorX = anchorX,
        gapPx = gapPx,
        labelWidthPx = labelWidthPx,
        chartWidthPx = chartWidthPx,
    )
    val labelY = gutters.top.roundToInt().coerceAtLeast(0)
    Text(
        text = text,
        style = typography.label,
        color = colors.glucoseValue,
        modifier = Modifier
            .onSizeChanged { labelWidthPx = it.width }
            .offset { IntOffset(labelX, labelY) }
            .background(MaterialTheme.colorScheme.surface)
            .padding(DdiaryDimensions.space1),
    )
}

internal fun chartReadoutText(
    template: String,
    timeText: String,
    valueText: String,
    eventTexts: List<String>,
    locale: Locale,
): String {
    var text = String.format(locale, template, timeText, valueText)
    for (eventText in eventTexts) {
        text = String.format(locale, template, text, eventText)
    }
    return text
}

internal fun chartReadoutLabelX(
    anchorX: Float,
    gapPx: Float,
    labelWidthPx: Int,
    chartWidthPx: Int,
): Int {
    val maxX = (chartWidthPx - labelWidthPx).coerceAtLeast(0)
    return (anchorX + gapPx).roundToInt().coerceIn(0, maxX)
}

internal fun chartReadoutAt(
    xInPlot: Float,
    geometry: ChartGeometry,
    formatting: ChartFormatting,
    labels: ChartReadoutLabels,
    events: List<ChartEvent> = emptyList(),
): ChartReadoutSnapshot? {
    val width = geometry.size.width
    if (width <= 0f) return null
    val fraction = (xInPlot / width).coerceIn(0f, 1f)
    val utcMs = geometry.viewport.startUtcMs +
        (geometry.viewport.spanMillis * fraction.toDouble()).toLong()
    val point = geometry.nearestPoint(utcMs)
    return point?.let { nearest ->
        val timeText = formatReadoutTime(nearest, formatting)
        val valueText = when (nearest.status) {
            GlucosePlausibilityStatus.LO -> labels.lo
            GlucosePlausibilityStatus.HI -> labels.hi
            else -> formatting.formatter.format(nearest.value, formatting.unit)
        }
        val nearby = events
            .filter { abs(it.utcMs - nearest.utcMs) <= READOUT_EVENT_WINDOW_MS }
            .sortedWith(compareBy<ChartEvent> { it.utcMs }.thenBy { it.id })
        val eventTexts = labels.eventLabels?.let { eventLabels ->
            nearby.mapNotNull { event -> chartEventReadoutText(event, formatting, eventLabels) }
        }.orEmpty()
        ChartReadoutSnapshot(
            point = nearest,
            x = geometry.xFor(nearest.utcMs),
            timeText = timeText,
            valueText = valueText,
            events = nearby,
            eventTexts = eventTexts,
        )
    }
}

private fun formatReadoutTime(point: ChartPoint, formatting: ChartFormatting): String =
    chartMarkerTimeText(point.utcMs, point.offsetSeconds, formatting.locale)
