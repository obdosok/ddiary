package com.ddiary.ui.screen.manualglucose

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.ddiary.ui.R
import com.ddiary.ui.theme.DdiaryColors
import com.ddiary.ui.theme.DdiaryDimensions
import com.ddiary.ui.theme.DdiaryTypography

private const val MARKER_BORDER_WIDTH_DP = 1

internal fun LazyListScope.readings(state: ManualGlucoseUiState, onRetryLoad: () -> Unit) {
    when (val readings = state.readings) {
        ManualGlucoseListState.Loading -> item { loadingState() }
        ManualGlucoseListState.Error -> item { listErrorState(onRetryLoad = onRetryLoad) }
        is ManualGlucoseListState.Loaded -> if (readings.rows.isEmpty()) {
            item { emptyState() }
        } else {
            items(readings.rows, key = { row -> row.id }) { row ->
                readingRow(row = row)
                val colors = DdiaryColors.from(MaterialTheme.colorScheme)
                HorizontalDivider(color = colors.divider)
            }
        }
    }
}

@Composable
internal fun listHeading() {
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    Text(
        text = stringResource(R.string.manual_glucose_list_heading),
        style = typography.sectionTitle,
        // sectionSpacing (24 dp) = this 8 dp + the LazyColumn's 16 dp fieldSpacing (spec 0006 sectionSpacing).
        modifier = Modifier
            .padding(top = DdiaryDimensions.sectionSpacing - DdiaryDimensions.fieldSpacing)
            .semantics { heading() },
    )
}

@Composable
private fun loadingState() {
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(DdiaryDimensions.fieldSpacing),
    ) {
        CircularProgressIndicator()
        Text(text = stringResource(R.string.manual_glucose_loading), style = typography.body)
    }
}

@Composable
private fun emptyState() {
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    Column {
        Text(text = stringResource(R.string.manual_glucose_empty_title), style = typography.sectionTitle)
        Text(text = stringResource(R.string.manual_glucose_empty_body), style = typography.body)
    }
}

@Composable
private fun listErrorState(onRetryLoad: () -> Unit) {
    val colors = DdiaryColors.from(MaterialTheme.colorScheme)
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    Column {
        Text(
            text = stringResource(R.string.manual_glucose_list_error),
            color = colors.validationError,
            style = typography.body,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        )
        TextButton(
            onClick = onRetryLoad,
            modifier = Modifier.heightIn(min = DdiaryDimensions.minTouchTarget),
        ) {
            Text(text = stringResource(R.string.common_retry), style = typography.label)
        }
    }
}

@Composable
private fun readingRow(row: ManualGlucoseRow) {
    val colors = DdiaryColors.from(MaterialTheme.colorScheme)
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = DdiaryDimensions.listRowMinHeight)
            .semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(DdiaryDimensions.fieldSpacing),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = row.valueText, style = typography.glucoseValue, color = colors.glucoseValue)
            Text(text = row.eventTimeText, style = typography.supporting, color = colors.glucoseUnit)
        }
        if (row.isOutOfRange) {
            outOfRangeMarker()
        }
    }
}

@Composable
private fun outOfRangeMarker() {
    val colors = DdiaryColors.from(MaterialTheme.colorScheme)
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    val markerDescription = stringResource(R.string.manual_glucose_out_of_range_marker_content_description)
    Surface(
        color = colors.outOfRangeContainer,
        shape = RoundedCornerShape(DdiaryDimensions.markerCorner),
        border = BorderStroke(MARKER_BORDER_WIDTH_DP.dp, colors.divider),
    ) {
        Text(
            text = stringResource(R.string.manual_glucose_out_of_range_marker),
            style = typography.marker,
            color = colors.outOfRangeContent,
            modifier = Modifier
                .padding(DdiaryDimensions.markerPadding)
                .semantics { contentDescription = markerDescription },
        )
    }
}
