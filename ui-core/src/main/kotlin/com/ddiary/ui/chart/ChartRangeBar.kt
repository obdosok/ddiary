package com.ddiary.ui.chart

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.ddiary.ui.R
import com.ddiary.ui.theme.DdiaryColors
import com.ddiary.ui.theme.DdiaryDimensions
import com.ddiary.ui.theme.DdiaryTypography

private const val CHIP_HORIZONTAL_PADDING_DP = 8

/**
 * Range chips 3 h · 6 h · 24 h · 3 d (only when a span callback is given: fullscreen, not Home)
 * with 48 dp targets that wrap at large font, plus the Now, Jump to date, and Fullscreen icon
 * buttons, which sit at the end of the row when there are no chips (UI spec 0006); no chip is
 * selected while zoomed. Compact chips keep the seven controls on one line at 360 dp when the font
 * scale is default. The actions data class keeps the optional callbacks under the parameter limit.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun chartRangeBar(
    selectedSpan: ChartSpan?,
    actions: ChartRangeBarActions,
    modifier: Modifier = Modifier,
) {
    val onSpanSelected = actions.onSpanSelected
    val leading = actions.leading
    if (leading != null) {
        Row(
            modifier = modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(modifier = Modifier.weight(1f)) { leading() }
            chartRangeIconButtons(actions)
        }
        return
    }
    FlowRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = if (onSpanSelected == null) Arrangement.End else Arrangement.Start,
        verticalArrangement = Arrangement.spacedBy(DdiaryDimensions.space1),
    ) {
        if (onSpanSelected != null) {
            ChartSpan.entries.forEach { span ->
                chartRangeChip(
                    label = stringResource(spanLabelRes(span)),
                    selected = span == selectedSpan,
                    onClick = { onSpanSelected(span) },
                )
            }
        }
        chartRangeIconButtons(actions)
    }
}

@Composable
private fun chartRangeIconButtons(actions: ChartRangeBarActions) {
    chartRangeIconButton(
        visible = actions.onNow != null,
        onClick = { actions.onNow?.invoke() },
        iconRes = R.drawable.ic_chart_now,
        labelRes = R.string.chart_now,
    )
    chartRangeIconButton(
        visible = actions.onJumpToDate != null,
        onClick = { actions.onJumpToDate?.invoke() },
        iconRes = R.drawable.ic_chart_jump_to_date,
        labelRes = R.string.chart_jump_to_date,
    )
    chartRangeIconButton(
        visible = actions.onFullscreen != null,
        onClick = { actions.onFullscreen?.invoke() },
        iconRes = R.drawable.ic_chart_fullscreen,
        labelRes = R.string.chart_fullscreen,
    )
}

@Composable
private fun chartRangeChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val colors = DdiaryColors.from(MaterialTheme.colorScheme)
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    val container = if (selected) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.surface
    }
    val content = if (selected) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        colors.glucoseValue
    }
    Box(
        modifier = Modifier
            .sizeIn(
                minWidth = DdiaryDimensions.minTouchTarget,
                minHeight = DdiaryDimensions.minTouchTarget,
            )
            .selectable(selected = selected, role = Role.Checkbox, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = typography.label,
            color = content,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier
                .clip(MaterialTheme.shapes.small)
                .background(container)
                .padding(
                    horizontal = CHIP_HORIZONTAL_PADDING_DP.dp,
                    vertical = DdiaryDimensions.space1,
                ),
        )
    }
}

@Composable
private fun chartRangeIconButton(
    visible: Boolean,
    onClick: () -> Unit,
    iconRes: Int,
    labelRes: Int,
) {
    if (!visible) return
    IconButton(
        onClick = onClick,
        modifier = Modifier.size(DdiaryDimensions.minTouchTarget),
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = stringResource(labelRes),
        )
    }
}

internal fun spanLabelRes(span: ChartSpan): Int = when (span) {
    ChartSpan.THREE_HOURS -> R.string.chart_range_3h
    ChartSpan.SIX_HOURS -> R.string.chart_range_6h
    ChartSpan.TWENTY_FOUR_HOURS -> R.string.chart_range_24h
    ChartSpan.THREE_DAYS -> R.string.chart_range_3d
}
