package com.ddiary.ui.chart

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import com.ddiary.ui.R
import com.ddiary.ui.theme.DdiaryDimensions

/**
 * Range chips 3 h · 6 h · 24 h · 3 d with 48 dp targets that wrap at large font, plus the Now
 * icon button (UI spec 0006); no chip is selected while the window has a zoomed span.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun chartRangeBar(
    selectedSpan: ChartSpan?,
    onSpanSelected: (ChartSpan) -> Unit,
    modifier: Modifier = Modifier,
    onNow: (() -> Unit)? = null,
) {
    FlowRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(DdiaryDimensions.space2),
        verticalArrangement = Arrangement.spacedBy(DdiaryDimensions.space1),
    ) {
        ChartSpan.entries.forEach { span ->
            FilterChip(
                selected = span == selectedSpan,
                onClick = { onSpanSelected(span) },
                modifier = Modifier
                    .heightIn(min = DdiaryDimensions.minTouchTarget)
                    .widthIn(min = DdiaryDimensions.minTouchTarget),
                label = { Text(text = stringResource(spanLabelRes(span))) },
            )
        }
        if (onNow != null) {
            IconButton(
                onClick = onNow,
                modifier = Modifier.size(DdiaryDimensions.minTouchTarget),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_chart_now),
                    contentDescription = stringResource(R.string.chart_now),
                )
            }
        }
    }
}

internal fun spanLabelRes(span: ChartSpan): Int = when (span) {
    ChartSpan.THREE_HOURS -> R.string.chart_range_3h
    ChartSpan.SIX_HOURS -> R.string.chart_range_6h
    ChartSpan.TWENTY_FOUR_HOURS -> R.string.chart_range_24h
    ChartSpan.THREE_DAYS -> R.string.chart_range_3d
}
