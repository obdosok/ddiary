package com.ddiary.platform.widget

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceModifier
import androidx.glance.LocalSize
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.cornerRadius
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.ColumnScope
import androidx.glance.layout.Row
import androidx.glance.layout.RowScope
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.semantics.contentDescription
import androidx.glance.semantics.semantics
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.ddiary.ui.R as UiR
import com.ddiary.ui.reading.LatestReadingSummary
import com.ddiary.ui.reading.contentDescription
import com.ddiary.ui.screen.home.HomeHeaderFreshness
import com.ddiary.ui.screen.home.HomeHeaderSource

private const val NO_VALUE = "\u2014"
private const val ARROW_SIZE_SP = 24
private const val UNIT_SIZE_SP = 13
private const val CAPTION_SIZE_SP = 12
private const val FOOTER_SIZE_SP = 11
private const val CORNER_RADIUS_DP = 16
private const val GAP_DP = 4

private data class ValueLine(
    val value: String,
    val unit: String,
    val arrow: String?,
    val delta: String?,
    val corner: String?,
    val valueColor: ColorProvider,
    val cornerColor: ColorProvider,
)

/** Whole widget in one tap target that opens the app on Home (UI spec 0015 sections 3 and 7). */
@Composable
internal fun widgetContent(context: Context, state: WidgetState) {
    val extraLines = if ((state as? WidgetState.Content)?.extension?.extraText != null) 1 else 0
    val layout = widgetLayout(LocalSize.current, extraLines)
    val description = when (state) {
        WidgetState.Empty -> context.getString(R.string.widget_no_data_yet)
        is WidgetState.Content -> state.spokenDescription(state.summary.contentDescription(context.resources))
    }
    Column(
        modifier = GlanceModifier.fillMaxSize()
            .background(WIDGET_BACKGROUND)
            .cornerRadius(CORNER_RADIUS_DP.dp)
            .padding(PADDING_DP.dp)
            .clickable(actionStartActivity(openAppIntent(context)))
            .semantics { contentDescription = description },
    ) {
        when (state) {
            WidgetState.Empty -> emptyContent(context, layout)
            is WidgetState.Content -> readingContent(context, state, layout)
        }
    }
}

@Composable
private fun emptyContent(context: Context, layout: WidgetLayout) {
    valueRow(ValueLine(NO_VALUE, "", null, null, null, WIDGET_MUTED, WIDGET_MUTED), layout)
    if (!layout.compact) {
        Text(context.getString(R.string.widget_no_data_yet), style = footerStyle(WIDGET_MUTED))
        Text(context.getString(R.string.widget_tap_to_open), style = footerStyle(WIDGET_MUTED))
    }
}

@Composable
private fun ColumnScope.readingContent(context: Context, state: WidgetState.Content, layout: WidgetLayout) {
    valueRow(valueLine(context, state), layout)
    if (layout.compact) return
    val noData = state.summary.freshness == HomeHeaderFreshness.NO_DATA
    if (!noData) chartBlock(context, state, layout.chartHeightDp)
    val footerColor = if (noData) WIDGET_WARNING else WIDGET_MUTED
    val caption = state.footerCaption(narrow = layout.twoLineValue)
    Text(caption ?: footerText(context, state.summary), style = footerStyle(footerColor), maxLines = 1)
    state.extension.extraText?.let { Text(it, style = footerStyle(WIDGET_MUTED), maxLines = 1) }
}

private fun valueLine(context: Context, state: WidgetState.Content): ValueLine {
    val summary = state.summary
    return when (summary.freshness) {
        HomeHeaderFreshness.NO_DATA -> ValueLine(NO_VALUE, "", null, null, null, WIDGET_MUTED, WIDGET_MUTED)
        HomeHeaderFreshness.STALE -> ValueLine(
            summary.valueText, summary.unitText, summary.arrowText, null,
            context.getString(UiR.string.header_stale_age, summary.ageText), WIDGET_MUTED, WIDGET_WARNING,
        )
        HomeHeaderFreshness.FRESH -> ValueLine(
            summary.valueText, summary.unitText, state.displayedArrow(), state.displayedDelta(), summary.ageText,
            rangeColor(state.extension) ?: WIDGET_TEXT,
            WIDGET_MUTED,
        )
    }
}

@Composable
private fun valueRow(line: ValueLine, layout: WidgetLayout) {
    val valueText = TextStyle(
        color = line.valueColor, fontSize = layout.valueSizeSp.sp, fontWeight = FontWeight.Bold,
    )
    Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
        Text(line.value, style = valueText)
        if (!layout.twoLineValue) unitText(line.unit)
        line.arrow?.let {
            Spacer(GlanceModifier.width(GAP_DP.dp))
            Text(it, style = TextStyle(color = line.valueColor, fontSize = ARROW_SIZE_SP.sp))
        }
        line.delta?.let {
            Spacer(GlanceModifier.width(GAP_DP.dp))
            Text(it, style = TextStyle(color = line.valueColor, fontSize = UNIT_SIZE_SP.sp))
        }
        if (!layout.twoLineValue) cornerText(line)
    }
    if (layout.twoLineValue && (line.unit.isNotEmpty() || line.corner != null)) {
        Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
            unitText(line.unit)
            cornerText(line)
        }
    }
}

@Composable
private fun unitText(unit: String) {
    if (unit.isEmpty()) return
    Spacer(GlanceModifier.width(GAP_DP.dp))
    Text(unit, style = TextStyle(color = WIDGET_MUTED, fontSize = UNIT_SIZE_SP.sp))
}

@Composable
private fun RowScope.cornerText(line: ValueLine) {
    line.corner?.let {
        Spacer(GlanceModifier.defaultWeight())
        Text(it, style = TextStyle(color = line.cornerColor, fontSize = CAPTION_SIZE_SP.sp), maxLines = 1)
    }
}

private fun footerStyle(color: ColorProvider) = TextStyle(color = color, fontSize = FOOTER_SIZE_SP.sp)

private fun footerText(context: Context, summary: LatestReadingSummary): String = when (summary.freshness) {
    HomeHeaderFreshness.NO_DATA -> context.getString(UiR.string.header_no_data_card, summary.ageText)
    HomeHeaderFreshness.STALE -> context.getString(UiR.string.header_stale_waiting)
    HomeHeaderFreshness.FRESH -> {
        val source = when (summary.source) {
            HomeHeaderSource.COMPANION -> context.getString(UiR.string.history_source_companion)
            HomeHeaderSource.FINGERSTICK -> context.getString(UiR.string.history_row_fingerstick)
            HomeHeaderSource.OTHER -> ""
        }
        val trend = if (summary.arrowText != null) context.getString(UiR.string.header_trend_from_source) else ""
        listOf(source, trend).filter { it.isNotEmpty() }.joinToString(" \u00B7 ")
    }
}

internal fun openAppIntent(context: Context): Intent =
    requireNotNull(launcherTapIntent(context)) {
        "The app has no launcher activity"
    }
