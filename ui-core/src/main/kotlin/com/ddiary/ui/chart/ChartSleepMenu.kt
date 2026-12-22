package com.ddiary.ui.chart

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.window.Dialog
import com.ddiary.ui.R
import com.ddiary.ui.theme.DdiaryDimensions
import com.ddiary.ui.theme.DdiaryTypography

@Composable
internal fun chartSleepLabels(): ChartSleepLabels = ChartSleepLabels(
    stageNames = mapOf(
        ChartSleepLevel.AWAKE to stringResource(R.string.chart_sleep_stage_awake),
        ChartSleepLevel.REM to stringResource(R.string.chart_sleep_stage_rem),
        ChartSleepLevel.LIGHT to stringResource(R.string.chart_sleep_stage_light),
        ChartSleepLevel.DEEP to stringResource(R.string.chart_sleep_stage_deep),
    ),
    slept = stringResource(R.string.chart_sleep_duration),
    menuLine = stringResource(R.string.chart_marker_menu_sleep),
    description = stringResource(R.string.chart_sleep_description),
    legend = stringResource(R.string.chart_sleep_legend),
    range = stringResource(R.string.chart_activity_range),
    stageLine = stringResource(R.string.chart_sleep_stage_line),
    sourceLine = stringResource(R.string.chart_activity_menu_source),
    sourceManual = stringResource(R.string.chart_activity_source_manual),
    sourceHealthConnect = stringResource(R.string.source_health_connect_title),
    minutes = stringResource(R.string.activity_duration_minutes),
    hoursMinutes = stringResource(R.string.age_hours_minutes),
    hours = stringResource(R.string.age_hours),
)

/** Details of the tapped bar: data only, no score, zone words or effect text (UI spec 0018 "Sleep strip"). */
@Composable
internal fun chartSleepMenuHost(markerTap: ChartMarkerTapController, content: ChartCanvasState) {
    val session = markerTap.sleepSession ?: return
    val lines = chartSleepDetailLines(session, content, chartSleepLabels())
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    Dialog(onDismissRequest = markerTap::dismissSleep) {
        Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surface) {
            Column(
                modifier = Modifier.padding(DdiaryDimensions.space4),
                verticalArrangement = Arrangement.spacedBy(DdiaryDimensions.space2),
            ) {
                lines.forEachIndexed { index, line ->
                    Text(text = line, style = if (index == 0) typography.body else typography.label)
                }
            }
        }
    }
}
