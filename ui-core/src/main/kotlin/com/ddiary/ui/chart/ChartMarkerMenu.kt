package com.ddiary.ui.chart

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.window.Dialog
import com.ddiary.ui.theme.DdiaryDimensions
import com.ddiary.ui.theme.DdiaryTypography

/** Small menu for a tap that hits several markers; each line acts like a single tap (UI spec 0006 section 4). */
@Composable
internal fun chartMarkerMenu(
    targets: List<ChartMarkerTarget>,
    content: ChartCanvasState,
    onSelect: (ChartMarkerTarget) -> Unit,
    onDismiss: () -> Unit,
) {
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    val eventLabels = chartEventLabels()
    val menuLabels = chartMarkerMenuLabels()
    val activityLabels = chartActivityLabels()
    val sleepLabels = chartSleepLabels()
    val lines = targets.mapNotNull { target ->
        val line = when (target) {
            is ChartMarkerTarget.Activity -> chartActivityMenuLine(target.span.session, content, activityLabels)
            is ChartMarkerTarget.Sleep -> chartSleepMenuLine(target.bar.session, content, sleepLabels)
            else -> chartMarkerMenuLine(target, content.formatting, eventLabels, menuLabels)
        }
        line?.let { target to it }
    }
    if (lines.isEmpty()) return
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surface,
        ) {
            Column(modifier = Modifier.padding(DdiaryDimensions.space2)) {
                for ((target, line) in lines) {
                    TextButton(
                        onClick = { onSelect(target) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = DdiaryDimensions.minTouchTarget),
                    ) {
                        Text(text = line, style = typography.label)
                    }
                }
            }
        }
    }
}
