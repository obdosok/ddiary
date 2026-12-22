package com.ddiary.ui.chart

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.window.Dialog
import com.ddiary.domain.activity.ActivityIntensity
import com.ddiary.domain.activity.ActivityType
import com.ddiary.ui.R
import com.ddiary.ui.theme.DdiaryDimensions
import com.ddiary.ui.theme.DdiaryTypography

@Composable
internal fun chartActivityLabels(): ChartActivityLabels = ChartActivityLabels(
    types = mapOf(
        ActivityType.WALKING to stringResource(R.string.activity_type_walking),
        ActivityType.RUNNING to stringResource(R.string.activity_type_running),
        ActivityType.CYCLING to stringResource(R.string.activity_type_cycling),
        ActivityType.SWIMMING to stringResource(R.string.activity_type_swimming),
        ActivityType.STRENGTH to stringResource(R.string.activity_type_strength),
        ActivityType.INTERVAL to stringResource(R.string.activity_type_interval),
        ActivityType.OTHER to stringResource(R.string.activity_type_other),
    ),
    intensities = mapOf(
        ActivityIntensity.LIGHT to stringResource(R.string.activity_intensity_light),
        ActivityIntensity.MODERATE to stringResource(R.string.activity_intensity_moderate),
        ActivityIntensity.VIGOROUS to stringResource(R.string.activity_intensity_vigorous),
    ),
    sourceManual = stringResource(R.string.chart_activity_source_manual),
    sourceHealthConnect = stringResource(R.string.source_health_connect_title),
    menuLine = stringResource(R.string.chart_marker_menu_activity),
    range = stringResource(R.string.chart_activity_range),
    duration = stringResource(R.string.activity_duration_minutes),
    intensityLine = stringResource(R.string.chart_activity_menu_intensity),
    sourceLine = stringResource(R.string.chart_activity_menu_source),
    sessionDescription = stringResource(R.string.chart_activity_session_description),
    scaleBpm = stringResource(R.string.chart_activity_scale_bpm),
    scaleSteps = stringResource(R.string.chart_activity_scale_steps),
    heartRateDescription = stringResource(R.string.chart_activity_band_heart_rate),
    stepsDescription = stringResource(R.string.chart_activity_band_steps),
    stepsStripDescription = stringResource(R.string.chart_activity_band_steps_strip),
    pointHeartRate = stringResource(R.string.chart_activity_point_heart_rate),
    pointSteps = stringResource(R.string.chart_activity_point_steps),
    pointBoth = stringResource(R.string.chart_activity_point_both),
    emptyDescription = stringResource(R.string.chart_activity_band_empty),
)

/** Details of the tapped span with Edit and Delete when the host provides them (UI spec 0018 "Marker menu"). */
@Composable
internal fun chartActivityMenuHost(
    markerTap: ChartMarkerTapController,
    content: ChartCanvasState,
    callbacks: ChartActivityCallbacks,
) {
    val session = markerTap.activitySession ?: return
    val labels = chartActivityLabels()
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    val lines = chartActivityDetailLines(session, content, labels)
    val onEdit = callbacks.onEditActivity?.takeIf { session.isManual }
    val onDelete = callbacks.onDeleteActivity
    Dialog(onDismissRequest = markerTap::dismissActivity) {
        Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surface) {
            Column(
                modifier = Modifier.padding(DdiaryDimensions.space4),
                verticalArrangement = Arrangement.spacedBy(DdiaryDimensions.space2),
            ) {
                lines.forEachIndexed { index, line ->
                    Text(text = line, style = if (index == 0) typography.body else typography.label)
                }
                if (onEdit != null || onDelete != null) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        if (onEdit != null) {
                            activityAction(R.string.chart_marker_edit) {
                                markerTap.dismissActivity()
                                onEdit(session.id)
                            }
                        }
                        if (onDelete != null) {
                            activityAction(R.string.composer_delete) {
                                markerTap.dismissActivity()
                                onDelete(session.id)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun activityAction(labelRes: Int, onClick: () -> Unit) {
    TextButton(onClick = onClick, modifier = Modifier.heightIn(min = DdiaryDimensions.minTouchTarget)) {
        Text(text = stringResource(labelRes))
    }
}
