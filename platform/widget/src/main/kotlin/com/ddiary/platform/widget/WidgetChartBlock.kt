package com.ddiary.platform.widget

import android.content.Context
import android.content.res.Configuration
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalSize
import androidx.glance.layout.ColumnScope
import androidx.glance.layout.ContentScale
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxWidth
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

private const val MIN_BITMAP_PX = 200
private const val MAX_BITMAP_PX = 720
private const val MAX_BITMAP_HEIGHT_PX = 720
private const val MIN_BITMAP_HEIGHT_PX = 50
private const val LABEL_SIZE_SP = 10

/**
 * The 4-hour line (plus the forecast hour when drawn) as an image with the hour labels at both ends, no axes
 * (UI spec 0015 section 2); the image
 * takes the height the other rows leave, [chartHeightDp] only sizes its bitmap.
 */
@Composable
internal fun ColumnScope.chartBlock(context: Context, state: WidgetState.Content, chartHeightDp: Int) {
    val forecast = state.drawnForecast()
    val density = context.resources.displayMetrics.density
    val widthPx = (LocalSize.current.width.value * density).toInt().coerceIn(MIN_BITMAP_PX, MAX_BITMAP_PX)
    val heightPx = (chartHeightDp * density).toInt().coerceIn(MIN_BITMAP_HEIGHT_PX, MAX_BITMAP_HEIGHT_PX)
    val night = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK ==
        Configuration.UI_MODE_NIGHT_YES
    val chart = buildWidgetChart(
        readings = state.readings,
        nowMs = state.nowMs,
        widthPx = widthPx.toFloat(),
        heightPx = heightPx.toFloat(),
        overlays = ChartOverlays(state.extension.rangeBandMgDl, forecast?.points),
    )
    Image(
        provider = ImageProvider(renderChartBitmap(chart, widthPx, heightPx, chartColors(night))),
        contentDescription = null,
        contentScale = ContentScale.FillBounds,
        modifier = GlanceModifier.fillMaxWidth().defaultWeight(),
    )
    val format = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withZone(ZoneId.systemDefault())
    val style = TextStyle(color = WIDGET_MUTED, fontSize = LABEL_SIZE_SP.sp)
    Row(modifier = GlanceModifier.fillMaxWidth()) {
        Text(format.format(Instant.ofEpochMilli(state.nowMs - WIDGET_WINDOW_MS)), style = style)
        Spacer(GlanceModifier.defaultWeight())
        Text(format.format(Instant.ofEpochMilli(widgetWindowEndMs(state.nowMs, forecast != null))), style = style)
    }
}
