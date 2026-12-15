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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import com.ddiary.ui.theme.DdiaryColors
import com.ddiary.ui.theme.DdiaryDimensions
import kotlinx.coroutines.delay

private const val AGE_REFRESH_MS = 60_000L

/**
 * Home layout before EP03: reading header, stat tiles, load-error banner, latest records, and
 * Full history (docs/specs/ui/0013-home-and-app-shell.md).
 */
@Composable
fun homeScreen(
    state: HomeUiState,
    actions: HomeActions,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
) {
    val colors = DdiaryColors.from(MaterialTheme.colorScheme)
    LaunchedEffect(Unit) {
        while (true) {
            delay(AGE_REFRESH_MS)
            actions.onMinuteTick()
        }
    }
    Surface(
        modifier = modifier.fillMaxSize(),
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
            )
            statTileGrid(tiles = state.tiles)
            state.basalReminder?.let { reminder ->
                basalReminderCard(
                    reminder = reminder,
                    onAddClick = { actions.onBasalAddClick(reminder.insulinId, reminder.standardDose) },
                )
            }
            if (state.loadError) {
                homeLoadErrorBanner(onRetryLoad = actions.onRetryLoad)
            }
            latestRecords(
                rows = state.latestRecords,
                loading = state.isLoading,
                loadFailed = state.loadError,
                actions = actions,
            )
        }
    }
}
