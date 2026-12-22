package com.ddiary.ui.screen.history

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
import com.ddiary.ui.R
import com.ddiary.ui.theme.DdiaryDimensions
import com.ddiary.ui.theme.DdiaryTypography

/**
 * Read-only details of an imported session; Show on chart and Delete (hide, through the shared
 * confirmation) are offered (docs/specs/ui/0018-activity-band-and-manual-activity.md section 4).
 */
@Composable
internal fun historyActivityDetailsDialog(
    lines: List<String>,
    onShowOnChart: () -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
) {
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    Dialog(onDismissRequest = onDismiss) {
        Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surface) {
            Column(
                modifier = Modifier.padding(DdiaryDimensions.space4),
                verticalArrangement = Arrangement.spacedBy(DdiaryDimensions.space2),
            ) {
                lines.forEachIndexed { index, line ->
                    Text(text = line, style = if (index == 0) typography.body else typography.label)
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(
                        onClick = {
                            onDismiss()
                            onShowOnChart()
                        },
                        modifier = Modifier.heightIn(min = DdiaryDimensions.minTouchTarget),
                    ) {
                        Text(text = stringResource(R.string.editor_show_on_chart))
                    }
                    TextButton(
                        onClick = {
                            onDismiss()
                            onDelete()
                        },
                        modifier = Modifier.heightIn(min = DdiaryDimensions.minTouchTarget),
                    ) {
                        Text(text = stringResource(R.string.composer_delete))
                    }
                }
            }
        }
    }
}
