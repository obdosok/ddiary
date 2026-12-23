package com.ddiary.ui.full.analytics

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.ddiary.domain.glucose.DisplayUnit
import com.ddiary.ui.full.R
import com.ddiary.ui.full.settings.rememberGlucoseFormatter
import com.ddiary.ui.theme.DdiaryColors
import com.ddiary.ui.theme.DdiaryDimensions
import com.ddiary.ui.theme.DdiaryTypography

private const val MIN_VALID_DAYS = 5
private val DOT_SIZE = 8.dp
private val SWATCH_SIZE = 12.dp
private val LINE_WIDTH = 24.dp
private val LINE_HEIGHT = 3.dp

/** The daily-balance ISF card (UI spec 0008 sections 2 and 3); not interactive apart from Retry. */
@Composable
internal fun dailyBalanceCard(state: DailyBalanceState, unit: DisplayUnit, onRetry: () -> Unit) {
    analyticsCard(Modifier.fillMaxWidth()) {
        Column(
            Modifier.padding(DdiaryDimensions.space4),
            verticalArrangement = Arrangement.spacedBy(DdiaryDimensions.space2),
        ) {
            header(unit)
            if (state.loading && state.model == null) LinearProgressIndicator(Modifier.fillMaxWidth())
            if (state.error) loadError(onRetry)
            when (val model = state.model) {
                is DailyBalanceModel.Series -> seriesContent(model.days, unit)
                DailyBalanceModel.NoCarbFactor -> body(stringResource(R.string.analytics_isf_no_carb_factor))
                null -> Unit
            }
        }
    }
}

@Composable
private fun header(unit: DisplayUnit) {
    Text(
        text = stringResource(R.string.analytics_isf_title),
        style = MaterialTheme.typography.titleMedium,
        modifier = Modifier.semantics { heading() },
    )
    meta(stringResource(R.string.analytics_isf_subtitle, rememberGlucoseFormatter().formatUnit(unit)))
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun seriesContent(days: List<DailyBalancePoint>, unit: DisplayUnit) {
    val colors = balanceColors()
    if (days.count { it.isfMgDlPerU != null } < MIN_VALID_DAYS) {
        body(stringResource(R.string.analytics_isf_few_days))
    } else {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(DdiaryDimensions.space3)) {
            legendItem(stringResource(R.string.analytics_isf_day)) {
                Box(Modifier.size(DOT_SIZE).background(colors.dot, CircleShape))
            }
            legendItem(stringResource(R.string.analytics_isf_median)) {
                Box(Modifier.width(LINE_WIDTH).height(LINE_HEIGHT).background(colors.series))
            }
        }
        isfChart(days, unit)
    }
    if (days.any { it.bolusUnits + it.basalUnits > 0.0 }) {
        Text(
            text = stringResource(R.string.analytics_isf_insulin),
            style = MaterialTheme.typography.titleSmall,
        )
        insulinChart(days, unit)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(DdiaryDimensions.space3)) {
            legendItem(stringResource(R.string.analytics_isf_bolus)) {
                Box(Modifier.size(SWATCH_SIZE).background(colors.bolus))
            }
            legendItem(stringResource(R.string.analytics_isf_basal)) {
                Box(Modifier.size(SWATCH_SIZE).background(colors.basal))
            }
        }
    }
    meta(stringResource(R.string.analytics_isf_note))
}

@Composable
private fun legendItem(text: String, mark: @Composable () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(DdiaryDimensions.space1),
    ) {
        mark()
        meta(text)
    }
}

@Composable
private fun body(text: String) {
    Text(text = text, style = DdiaryTypography.from(MaterialTheme.typography).body)
}

@Composable
private fun meta(text: String) {
    Text(
        text = text,
        style = DdiaryTypography.from(MaterialTheme.typography).meta,
        color = DdiaryColors.from(MaterialTheme.colorScheme).glucoseUnit,
    )
}

@Composable
private fun loadError(onRetry: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(R.string.analytics_isf_error),
            style = DdiaryTypography.from(MaterialTheme.typography).body,
            color = DdiaryColors.from(MaterialTheme.colorScheme).validationError,
            modifier = Modifier.weight(1f),
        )
        TextButton(onClick = onRetry, modifier = Modifier.heightIn(min = DdiaryDimensions.minTouchTarget)) {
            Text(stringResource(R.string.analytics_retry))
        }
    }
}
