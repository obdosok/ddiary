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
import androidx.glance.layout.Row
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
private const val VALUE_SIZE_SP = 34
private const val ARROW_SIZE_SP = 24
private const val UNIT_SIZE_SP = 13
private const val CAPTION_SIZE_SP = 12
private const val FOOTER_SIZE_SP = 11
private const val CORNER_RADIUS_DP = 16
private const val PADDING_DP = 8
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
    val compact = LocalSize.current.height < FULL_SIZE.height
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
            WidgetState.Empty -> emptyContent(context, compact)
            is WidgetState.Content -> readingContent(context, state, compact)
        }
    }
}

@Composable
private fun emptyContent(context: Context, compact: Boolean) {
    valueRow(ValueLine(NO_VALUE, "", null, null, null, WIDGET_MUTED, WIDGET_MUTED))
    if (!compact) {
        Text(context.getString(R.string.widget_no_data_yet), style = footerStyle(WIDGET_MUTED))
        Text(context.getString(R.string.widget_tap_to_open), style = footerStyle(WIDGET_MUTED))
    }
}

@Composable
private fun readingContent(context: Context, state: WidgetState.Content, compact: Boolean) {
    valueRow(valueLine(context, state))
    if (compact) return
    val noData = state.summary.freshness == HomeHeaderFreshness.NO_DATA
    if (!noData) chartBlock(context, state)
    val footerColor = if (noData) WIDGET_WARNING else WIDGET_MUTED
    Text(footerText(context, state.summary), style = footerStyle(footerColor), maxLines = 1)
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
private fun valueRow(line: ValueLine) {
    Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
        Text(
            line.value,
            style = TextStyle(color = line.valueColor, fontSize = VALUE_SIZE_SP.sp, fontWeight = FontWeight.Bold),
        )
        if (line.unit.isNotEmpty()) {
            Spacer(GlanceModifier.width(GAP_DP.dp))
            Text(line.unit, style = TextStyle(color = WIDGET_MUTED, fontSize = UNIT_SIZE_SP.sp))
        }
        line.arrow?.let {
            Spacer(GlanceModifier.width(GAP_DP.dp))
            Text(it, style = TextStyle(color = line.valueColor, fontSize = ARROW_SIZE_SP.sp))
        }
        line.delta?.let {
            Spacer(GlanceModifier.width(GAP_DP.dp))
            Text(it, style = TextStyle(color = line.valueColor, fontSize = UNIT_SIZE_SP.sp))
        }
        line.corner?.let {
            Spacer(GlanceModifier.defaultWeight())
            Text(it, style = TextStyle(color = line.cornerColor, fontSize = CAPTION_SIZE_SP.sp), maxLines = 1)
        }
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

private fun openAppIntent(context: Context): Intent =
    requireNotNull(context.packageManager.getLaunchIntentForPackage(context.packageName)) {
        "The app has no launcher activity"
    }
