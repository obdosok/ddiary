package com.ddiary.ui.screen.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.ddiary.ui.R
import com.ddiary.ui.component.TimelineRowContent
import com.ddiary.ui.component.timelineRow
import com.ddiary.ui.theme.DdiaryColors
import com.ddiary.ui.theme.DdiaryDimensions
import com.ddiary.ui.theme.DdiaryTypography

/** Pre-EP03 Home records area: up to three latest records and the Full history button. */
@Composable
internal fun latestRecords(
    rows: List<HomeRecordRow>,
    loading: Boolean,
    loadFailed: Boolean,
    actions: HomeActions,
    modifier: Modifier = Modifier,
) {
    val colors = DdiaryColors.from(MaterialTheme.colorScheme)
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(DdiaryDimensions.space2),
    ) {
        if (rows.isNotEmpty()) {
            rows.forEach { row ->
                timelineRow(
                    row = row.toTimelineRowContent(),
                    onClick = if (row.editable) {
                        actions.onRecordClick?.let { click -> { click(row.id) } }
                    } else {
                        null
                    },
                    onClickLabel = stringResource(R.string.history_row_edit_action),
                )
            }
            OutlinedButton(
                onClick = actions.onFullHistoryClick,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = DdiaryDimensions.minTouchTarget),
            ) {
                Text(
                    text = stringResource(R.string.home_full_history),
                    style = typography.label,
                )
            }
        } else if (!loading && !loadFailed) {
            Text(
                text = stringResource(R.string.home_records_empty),
                style = typography.body,
                color = colors.glucoseUnit,
            )
        }
    }
}

private fun HomeRecordRow.toTimelineRowContent(): TimelineRowContent = TimelineRowContent(
    kind = kind,
    title = valueText,
    eventTimeText = eventTimeText,
    unitText = unitText,
    subtitleText = subtitleText,
    isOutOfRange = isOutOfRange,
)
