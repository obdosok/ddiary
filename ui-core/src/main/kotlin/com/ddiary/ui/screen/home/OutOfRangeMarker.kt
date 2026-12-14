package com.ddiary.ui.screen.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.ddiary.ui.R
import com.ddiary.ui.theme.DdiaryColors
import com.ddiary.ui.theme.DdiaryDimensions
import com.ddiary.ui.theme.DdiaryTypography

private const val MARKER_BORDER_WIDTH_DP = 1

/** Neutral out-of-range label from UI spec 0001; never red or alarm-styled. */
@Composable
internal fun outOfRangeMarker(modifier: Modifier = Modifier) {
    val colors = DdiaryColors.from(MaterialTheme.colorScheme)
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    val markerDescription = stringResource(R.string.manual_glucose_out_of_range_marker_content_description)
    Surface(
        modifier = modifier,
        color = colors.outOfRangeContainer,
        shape = MaterialTheme.shapes.small,
        border = BorderStroke(MARKER_BORDER_WIDTH_DP.dp, colors.divider),
    ) {
        Text(
            text = stringResource(R.string.manual_glucose_out_of_range_marker),
            style = typography.meta,
            color = colors.outOfRangeContent,
            modifier = Modifier
                .padding(PaddingValues(horizontal = DdiaryDimensions.space2, vertical = DdiaryDimensions.space1))
                .semantics { contentDescription = markerDescription },
        )
    }
}
