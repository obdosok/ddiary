package com.ddiary.ui.screen.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import com.ddiary.ui.extension.ChartSlots
import com.ddiary.ui.theme.DdiaryColors
import com.ddiary.ui.theme.DdiaryDimensions

/**
 * Home layout (UI specs 0006, 0013): reading header, one row of stat tiles with the extra-tiles
 * slot, basal reminder, load-error banner, and the chart card taking the remaining viewport
 * height (at least 160 dp) while large font scales scroll.
 */
@Composable
fun homeScreen(
    state: HomeUiState,
    actions: HomeActions,
    chart: HomeChart,
    contentPadding: PaddingValues,
    slots: ChartSlots = ChartSlots(),
) {
    val colors = DdiaryColors.from(MaterialTheme.colorScheme)
    Surface(
        modifier = Modifier.fillMaxSize(),
        color = colors.screenBackground,
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(contentPadding),
        ) {
            val verticalPaddingPx = with(LocalDensity.current) {
                HomeCardGap.roundToPx()
            }
            val viewportHeightPx = (constraints.maxHeight - 2 * verticalPaddingPx).coerceAtLeast(0)
            val scrollState = rememberScrollState()
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(scrollState),
            ) {
                Layout(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = HomeCardGap),
                    content = {
                        homeFixedSections(state, actions, slots)
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = DdiaryDimensions.screenPadding),
                            propagateMinConstraints = true,
                        ) {
                            homeChartCard(
                                chart = chart,
                                slots = slots,
                                onOpenSources = actions.onOpenSources,
                            )
                        }
                    },
                ) { measurables, constraints ->
                    measureHomeLayout(measurables, constraints, viewportHeightPx)
                }
            }
        }
    }
}

@Composable
private fun homeFixedSections(
    state: HomeUiState,
    actions: HomeActions,
    slots: ChartSlots,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = DdiaryDimensions.screenPadding),
        verticalArrangement = Arrangement.spacedBy(HomeCardGap),
    ) {
        glucoseHeader(
            reading = state.latestReading,
            showNoReading = !state.isLoading && !state.loadError,
            onRefresh = actions.onRefresh,
            onOpenSources = actions.onOpenSources,
            slots = HeaderSlots(
                trailing = slots.headerTrailing,
                delta = slots.headerDelta,
                meta = slots.headerMeta,
            ),
        )
        statTileGrid(
            tiles = state.tiles,
            onMealClick = actions.onRecordClick,
            extraTile = slots.extraTiles,
            slots = slots,
        )
        state.basalReminder?.let { reminder ->
            basalReminderCard(
                reminder = reminder,
                onAddClick = { actions.onBasalAddClick(reminder.insulinId, reminder.standardDose) },
            )
        }
        slots.reminderExtras?.invoke()
        actions.backgroundSetup?.let { backgroundSetupCard(it) }
        if (state.loadError) {
            homeLoadErrorBanner(onRetryLoad = actions.onRetryLoad)
        }
    }
}

private fun MeasureScope.measureHomeLayout(
    measurables: List<Measurable>,
    constraints: Constraints,
    viewportHeightPx: Int,
): MeasureResult {
    val width = constraints.maxWidth
    val gap = HomeCardGap.roundToPx()
    val fixed = measurables[0].measure(Constraints(minWidth = width, maxWidth = width))
    val gapBeforeChart = if (fixed.height > 0) gap else 0
    val remainingHeight = (viewportHeightPx - fixed.height - gapBeforeChart).coerceAtLeast(0)
    val chartMinHeight = HOME_CHART_MIN_HEIGHT_DP.dp.roundToPx()
    val chart = measurables[1].measure(
        Constraints(
            minWidth = width,
            maxWidth = width,
            minHeight = maxOf(chartMinHeight, remainingHeight),
        ),
    )
    val height = fixed.height + gapBeforeChart + chart.height
    return layout(width, height) {
        fixed.placeRelative(0, 0)
        chart.placeRelative(0, fixed.height + gapBeforeChart)
    }
}
