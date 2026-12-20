package com.ddiary.ui.full.analytics

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.ddiary.insights.AnalyticsPeriod
import com.ddiary.ui.full.R
import com.ddiary.ui.theme.DdiaryDimensions

private const val CHECK_MARK = "✓"

/** Four single-select period chips; the selected one is marked by a check and its container colour. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun periodChips(
    selected: AnalyticsPeriod,
    onSelect: (AnalyticsPeriod) -> Unit,
    modifier: Modifier = Modifier,
) {
    FlowRow(modifier = modifier, horizontalArrangement = Arrangement.spacedBy(DdiaryDimensions.space2)) {
        AnalyticsPeriod.entries.forEach { period ->
            val isSelected = period == selected
            FilterChip(
                selected = isSelected,
                onClick = { onSelect(period) },
                modifier = Modifier.heightIn(min = DdiaryDimensions.minTouchTarget),
                label = { Text(stringResource(R.string.analytics_period_days, period.days)) },
                leadingIcon = if (isSelected) {
                    { Text(CHECK_MARK) }
                } else {
                    null
                },
            )
        }
    }
}
