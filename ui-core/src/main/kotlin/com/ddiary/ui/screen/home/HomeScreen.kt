package com.ddiary.ui.screen.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.ddiary.ui.extension.ChartSlots
import com.ddiary.ui.theme.DdiaryColors
import com.ddiary.ui.theme.DdiaryDimensions

/**
 * Home layout (UI specs 0006, 0013): reading header, stat tiles with the extra-tiles slot, basal
 * reminder, load-error banner, and the chart card in place of the latest records.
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
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(contentPadding)
                .verticalScroll(rememberScrollState())
                .padding(DdiaryDimensions.screenPadding),
            verticalArrangement = Arrangement.spacedBy(DdiaryDimensions.sectionGap),
        ) {
            glucoseHeader(
                reading = state.latestReading,
                showNoReading = !state.isLoading && !state.loadError,
                onRefresh = actions.onRefresh,
                onOpenSources = actions.onOpenSources,
                slots = HeaderSlots(
                    trailing = slots.headerTrailing,
                    meta = slots.headerMeta,
                ),
            )
            statTileGrid(tiles = state.tiles)
            slots.extraTiles?.invoke()
            state.basalReminder?.let { reminder ->
                basalReminderCard(
                    reminder = reminder,
                    onAddClick = { actions.onBasalAddClick(reminder.insulinId, reminder.standardDose) },
                )
            }
            if (state.loadError) {
                homeLoadErrorBanner(onRetryLoad = actions.onRetryLoad)
            }
            homeChartCard(
                chart = chart,
                slots = slots,
                onOpenSources = actions.onOpenSources,
            )
        }
    }
}
