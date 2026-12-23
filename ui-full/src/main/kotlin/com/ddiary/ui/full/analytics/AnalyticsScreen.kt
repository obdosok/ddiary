package com.ddiary.ui.full.analytics

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ddiary.domain.glucose.DisplayUnit
import com.ddiary.insights.AnalyticsPeriod
import com.ddiary.insights.PeriodMetrics
import com.ddiary.insights.Sufficiency
import com.ddiary.ui.format.GlucoseFormatter
import com.ddiary.ui.full.R
import com.ddiary.ui.full.home.rememberRangeColors
import com.ddiary.ui.full.settings.rememberGlucoseFormatter
import com.ddiary.ui.theme.DdiaryColors
import com.ddiary.ui.theme.DdiaryDimensions
import com.ddiary.ui.theme.DdiaryTypography
import java.time.ZoneId
import kotlin.math.roundToInt

private const val PERCENT = 100

/** Stateful entry of the shell: collects [viewModel] and refreshes on each return to the screen. */
@Composable
fun analyticsRoute(
    viewModel: AnalyticsViewModel,
    balance: DailyBalanceViewModel,
    unit: DisplayUnit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val balanceState by balance.state.collectAsStateWithLifecycle()
    LifecycleResumeEffect(viewModel, balance) {
        viewModel.onResume()
        balance.onResume()
        onPauseOrDispose {}
    }
    val actions = AnalyticsActions(viewModel::onPeriodSelected, viewModel::onRetry)
    analyticsScreen(state, unit, actions, modifier) {
        dailyBalanceCard(balanceState, unit, balance::onRetry)
    }
}

/**
 * The `full` Analytics screen (UI spec 0008): period chips, then the states and elements of section 2.
 * [balanceCard] loads on its own, so it shows in every state of the metrics.
 */
@Composable
fun analyticsScreen(
    state: AnalyticsUiState,
    unit: DisplayUnit,
    actions: AnalyticsActions,
    modifier: Modifier = Modifier,
    balanceCard: @Composable () -> Unit = {},
) {
    val formatter = rememberGlucoseFormatter()
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(DdiaryDimensions.screenPadding),
        verticalArrangement = Arrangement.spacedBy(DdiaryDimensions.space3),
    ) {
        Text(
            text = stringResource(R.string.analytics_title),
            style = MaterialTheme.typography.headlineSmall,
            modifier = Modifier.semantics { heading() },
        )
        periodChips(state.selectedPeriod, actions.onPeriodSelected)
        if (state.loading) LinearProgressIndicator(Modifier.fillMaxWidth())
        if (state.error) errorBanner(actions.onRetry)
        val metrics = state.metrics
        when {
            metrics == null -> balanceCard()
            metrics.sufficiency == Sufficiency.NO_DATA -> {
                noDataCard(metrics.period.days)
                balanceCard()
            }
            else -> content(metrics, unit, formatter, balanceCard)
        }
    }
}

@Composable
private fun content(
    metrics: PeriodMetrics,
    unit: DisplayUnit,
    formatter: GlucoseFormatter,
    balanceCard: @Composable () -> Unit,
) {
    val colors = DdiaryColors.from(MaterialTheme.colorScheme)
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    val locale = LocalConfiguration.current.locales[0]
    val (from, to) = periodLineDates(metrics.windowStartUtcMs, metrics.windowEndUtcMs, locale, ZoneId.systemDefault())
    Text(
        text = stringResource(
            R.string.analytics_period_line,
            from,
            to,
            (metrics.coverage * PERCENT).roundToInt(),
            metrics.daysWithData,
        ),
        style = typography.meta,
        color = colors.glucoseUnit,
    )
    when (metrics.sufficiency) {
        Sufficiency.LOW_COVERAGE -> noteCard(
            stringResource(R.string.analytics_low_coverage, (metrics.coverage * PERCENT).roundToInt()),
            rememberRangeColors().high.copy(alpha = LOW_DATA_ALPHA)
                .compositeOver(MaterialTheme.colorScheme.surface),
            MaterialTheme.colorScheme.onSurface,
        )
        Sufficiency.SHORT_PERIOD -> noteCard(
            stringResource(R.string.analytics_short_period),
            MaterialTheme.colorScheme.surfaceContainer,
            MaterialTheme.colorScheme.onSurface,
        )
        else -> Unit
    }
    rangeBandsCard(metrics, unit, formatter)
    analyticsTiles(metrics, unit, formatter)
    agpCard(metrics, unit, formatter)
    balanceCard()
    Text(text = stringResource(R.string.analytics_footer), style = typography.meta, color = colors.glucoseUnit)
}

@Composable
private fun agpCard(metrics: PeriodMetrics, unit: DisplayUnit, formatter: GlucoseFormatter) {
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    analyticsCard(Modifier.fillMaxWidth()) {
        Column(
            Modifier.padding(DdiaryDimensions.space4),
            verticalArrangement = Arrangement.spacedBy(DdiaryDimensions.space2),
        ) {
            Text(text = stringResource(R.string.analytics_agp_title), style = typography.meta)
            if (metrics.agp.bins.all { it == null }) {
                Text(text = stringResource(R.string.analytics_agp_empty), style = typography.body)
            } else {
                agpChart(metrics, unit, formatter)
            }
        }
    }
}

@Composable
private fun noDataCard(days: Int) {
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    analyticsCard(Modifier.fillMaxWidth()) {
        Column(
            Modifier.padding(DdiaryDimensions.space4),
            verticalArrangement = Arrangement.spacedBy(DdiaryDimensions.space1),
        ) {
            Text(text = stringResource(R.string.analytics_no_data_title, days), style = typography.body)
            Text(text = stringResource(R.string.analytics_no_data_body), style = typography.meta)
        }
    }
}

private const val LOW_DATA_ALPHA = 0.16f

@Composable
private fun noteCard(text: String, container: Color, onContainer: Color) {
    analyticsCard(Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite }, container) {
        Text(
            text = text,
            style = DdiaryTypography.from(MaterialTheme.typography).body,
            color = onContainer,
            modifier = Modifier.padding(DdiaryDimensions.space4),
        )
    }
}

@Composable
private fun errorBanner(onRetry: () -> Unit) {
    val colors = DdiaryColors.from(MaterialTheme.colorScheme)
    Row(
        modifier = Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(R.string.analytics_load_error),
            style = DdiaryTypography.from(MaterialTheme.typography).body,
            color = colors.validationError,
            modifier = Modifier.weight(1f),
        )
        TextButton(onClick = onRetry, modifier = Modifier.heightIn(min = DdiaryDimensions.minTouchTarget)) {
            Text(stringResource(R.string.analytics_retry))
        }
    }
}
