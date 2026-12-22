package com.ddiary.ui.screen.history

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.ddiary.ui.R
import com.ddiary.ui.theme.DdiaryColors
import com.ddiary.ui.theme.DdiaryDimensions
import com.ddiary.ui.theme.DdiaryTypography

private val EARLIER_INDICATOR_SIZE = 24.dp
private val EARLIER_INDICATOR_STROKE = 2.dp

/**
 * History list per UI spec 0004: title, day headers, `TimelineRow` rows, empty/loading/error
 * states, and an end-of-list indicator that loads the previous 7 days. Passing [onRecordClick]
 * turns each row into the editor entry point (T04.14).
 */
@Composable
fun historyScreen(
    state: HistoryUiState,
    actions: HistoryActions,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    onRecordClick: ((String) -> Unit)? = null,
) {
    val colors = DdiaryColors.from(MaterialTheme.colorScheme)
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    val listState = rememberLazyListState()
    Surface(
        modifier = modifier.fillMaxSize(),
        color = colors.screenBackground,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(contentPadding),
        ) {
            Text(
                text = stringResource(R.string.history_title),
                style = typography.title,
                color = colors.glucoseValue,
                modifier = Modifier
                    .padding(horizontal = DdiaryDimensions.screenPadding, vertical = DdiaryDimensions.space2)
                    .semantics { heading() },
            )
            historySearchSection(state = state, actions = actions)
            if (state.loadError) {
                historyLoadErrorBanner(
                    onRetryLoad = actions.onRetryLoad,
                    modifier = Modifier.padding(
                        horizontal = DdiaryDimensions.screenPadding,
                        vertical = DdiaryDimensions.space2,
                    ),
                )
            }
            when {
                state.isLoading -> Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator()
                }
                state.days.isNotEmpty() -> historyList(
                    state = state,
                    actions = actions,
                    listState = listState,
                    onRecordClick = onRecordClick,
                )
                !state.loadError -> historyEmptyState(state, colors, typography)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun historySearchSection(state: HistoryUiState, actions: HistoryActions) {
    val showSearch = state.searchQuery.isNotBlank() || state.days.isNotEmpty() || state.hasMore
    if (showSearch) {
        historySearchField(
            query = state.searchQuery,
            onQueryChange = actions.onSearchQueryChanged,
            modifier = Modifier.padding(
                horizontal = DdiaryDimensions.screenPadding,
                vertical = DdiaryDimensions.space2,
            ),
        )
    }
    if (state.hasAirShots) {
        FilterChip(
            selected = state.showAirShots,
            onClick = { actions.onShowAirShotsChanged(!state.showAirShots) },
            label = { Text(stringResource(R.string.history_show_air_shots)) },
            modifier = Modifier.padding(horizontal = DdiaryDimensions.screenPadding),
        )
    }
}

@Composable
private fun historyEmptyState(state: HistoryUiState, colors: DdiaryColors, typography: DdiaryTypography) {
    Text(
        text = if (state.searchQuery.isNotBlank()) {
            stringResource(R.string.history_no_results, state.searchQuery.trim())
        } else {
            stringResource(R.string.history_empty)
        },
        style = typography.body,
        color = colors.glucoseUnit,
        modifier = Modifier
            .padding(DdiaryDimensions.screenPadding)
            .semantics { liveRegion = LiveRegionMode.Polite },
    )
}

@Composable
private fun historyList(
    state: HistoryUiState,
    actions: HistoryActions,
    listState: LazyListState,
    onRecordClick: ((String) -> Unit)?,
) {
    var detailsId by rememberSaveable { mutableStateOf<String?>(null) }
    val details = detailsId?.let { id ->
        state.days.firstNotNullOfOrNull { day -> day.rows.firstOrNull { it.id == id && it.activity != null } }
    }
    val onDelete = actions.activity?.onDelete
    val onShowOnChart = actions.activity?.onShowOnChart
    if (details?.activity != null && onDelete != null && onShowOnChart != null) {
        historyActivityDetailsDialog(
            lines = details.activity.detailLines,
            onShowOnChart = { onShowOnChart(details.activity.start) },
            onDelete = { onDelete(details.id) },
            onDismiss = { detailsId = null },
        )
    }
    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = DdiaryDimensions.screenPadding,
            end = DdiaryDimensions.screenPadding,
            top = DdiaryDimensions.space1,
            bottom = DdiaryDimensions.space6,
        ),
    ) {
        state.days.forEach { day ->
            item(key = "day-${day.localEpochDay}") {
                historyDayHeader(title = day.title)
            }
            items(day.rows, key = { "${it.kind}-${it.id}" }) { row ->
                historyRow(
                    row = row,
                    onClick = rowClick(row, onRecordClick, actions.activity) { detailsId = row.id },
                    photoThumbnails = actions.photoThumbnails,
                )
            }
        }
        if (state.hasMore && !state.loadError) {
            item(key = "earlier") {
                LaunchedEffect(state.hasMore, state.isLoadingEarlier, state.days.size) {
                    if (state.hasMore && !state.isLoadingEarlier) actions.onLoadEarlier()
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = DdiaryDimensions.minTouchTarget),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(EARLIER_INDICATOR_SIZE),
                        strokeWidth = EARLIER_INDICATOR_STROKE,
                    )
                }
            }
        }
    }
}

/** Manual session: composer form; imported: read-only details; other rows follow [onRecordClick]. */
private fun rowClick(
    row: HistoryRowUi,
    onRecordClick: ((String) -> Unit)?,
    activity: HistoryActivityActions?,
    onShowDetails: () -> Unit,
): (() -> Unit)? = when {
    row.activity != null -> activity?.let { actions ->
        if (row.activity.isManual) ({ actions.onEdit(row.id) }) else onShowDetails
    }
    row.editable -> onRecordClick?.let { click -> { click(row.id) } }
    else -> null
}
