package com.ddiary.ui.chart

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.text.rememberTextMeasurer
import com.ddiary.ui.R
import com.ddiary.ui.theme.DdiaryTypography

@Composable
internal fun chartCanvasLabels(unitColor: Color): ChartCanvasLabels {
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    return ChartCanvasLabels(
        lo = stringResource(R.string.chart_lo),
        hi = stringResource(R.string.chart_hi),
        style = typography.meta.copy(color = unitColor),
        textMeasurer = rememberTextMeasurer(),
    )
}

@Composable
internal fun chartAccessibility(
    content: ChartCanvasState,
    navigation: ChartNavigationCallbacks,
): Pair<String, List<CustomAccessibilityAction>> {
    val earlierLabel = stringResource(R.string.chart_action_earlier)
    val laterLabel = stringResource(R.string.chart_action_later)
    return chartSummary(content) to chartAccessibilityActions(navigation, earlierLabel, laterLabel)
}
