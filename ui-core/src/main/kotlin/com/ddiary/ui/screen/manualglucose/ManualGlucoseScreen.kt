package com.ddiary.ui.screen.manualglucose

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ddiary.ui.R
import com.ddiary.ui.screen.composer.ComposerUiEffect
import com.ddiary.ui.screen.composer.ComposerViewModel
import com.ddiary.ui.screen.composer.composerSheet
import com.ddiary.ui.theme.DdiaryColors
import com.ddiary.ui.theme.DdiaryDimensions
import com.ddiary.ui.theme.DdiaryTypography
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow

private const val SAVED_ANNOUNCEMENT_VISIBLE_MS = 4_000L
private const val FLOATING_ACTION_CLEARANCE_DP = 88

/**
 * Manual Glucose Entry & List screen (docs/specs/ui/0001-manual-glucose.md).
 *
 * The entry is an object with an `invoke` operator so call sites read `ManualGlucoseScreen(viewModel)`.
 *
 * The composer FAB, sheet, and "Saved" snackbar are the temporary entry point until T11.28 adds the
 * app shell (docs/specs/ui/0013-home-and-app-shell.md).
 */
object ManualGlucoseScreen {
    @Composable
    operator fun invoke(viewModel: ManualGlucoseViewModel, composer: ComposerViewModel) {
        val state by viewModel.state.collectAsStateWithLifecycle()
        val composerState by composer.state.collectAsStateWithLifecycle()
        val savedAnnounces = savedAnnouncementCount(viewModel.effects)
        val savedVisible = savedConfirmationVisible(savedAnnounces)
        val snackbarHostState = composerSnackbarHost(composer.effects)
        val colors = DdiaryColors.from(MaterialTheme.colorScheme)
        Box(modifier = Modifier.fillMaxSize()) {
            screenList(state, savedAnnounces, savedVisible, viewModel, colors)
            composerEntry(composer, snackbarHostState)
        }
        if (composerState.isOpen) {
            composerSheet(composer)
        }
        screenDialogs(state, viewModel)
    }
}

@Composable
private fun screenList(
    state: ManualGlucoseUiState,
    savedAnnounces: Int,
    savedVisible: Boolean,
    viewModel: ManualGlucoseViewModel,
    colors: DdiaryColors,
) {
    Surface(modifier = Modifier.fillMaxSize(), color = colors.screenBackground) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = DdiaryDimensions.screenPadding,
                top = DdiaryDimensions.screenPadding,
                end = DdiaryDimensions.screenPadding,
                bottom = FLOATING_ACTION_CLEARANCE_DP.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(DdiaryDimensions.space4),
        ) {
            item { screenTitle() }
            item {
                entrySection(
                    state = state,
                    onValueChange = viewModel::onValueChanged,
                    onSave = viewModel::onSaveClicked,
                    onOpenDatePicker = { viewModel.onDatePickerVisibilityChanged(true) },
                    onOpenTimePicker = { viewModel.onTimePickerVisibilityChanged(true) },
                )
            }
            if (savedVisible) {
                item(key = savedAnnounces) { savedConfirmation() }
            }
            item { listHeading() }
            readings(state = state, onRetryLoad = viewModel::onRetryLoad)
        }
    }
}

@Composable
private fun BoxScope.composerEntry(composer: ComposerViewModel, snackbarHostState: SnackbarHostState) {
    ExtendedFloatingActionButton(
        onClick = composer::onOpened,
        modifier = Modifier
            .align(Alignment.BottomEnd)
            .padding(DdiaryDimensions.screenPadding),
    ) {
        Text(text = stringResource(R.string.nav_add_content_description))
    }
    SnackbarHost(
        hostState = snackbarHostState,
        modifier = Modifier
            .align(Alignment.BottomCenter)
            .padding(bottom = FLOATING_ACTION_CLEARANCE_DP.dp),
    )
}

@Composable
private fun screenDialogs(state: ManualGlucoseUiState, viewModel: ManualGlucoseViewModel) {
    state.pendingOutOfRange?.let { confirmation ->
        outOfRangeDialog(
            confirmation = confirmation,
            onConfirm = viewModel::onOutOfRangeConfirmed,
            onDismiss = viewModel::onOutOfRangeDismissed,
        )
    }
    if (state.datePickerVisible) {
        datePickerDialog(
            initialDate = state.selectedDate,
            onDateSelected = viewModel::onDateSelected,
            onDismiss = { viewModel.onDatePickerVisibilityChanged(false) },
        )
    }
    if (state.timePickerVisible) {
        timePickerDialog(
            initialTime = state.selectedTime,
            onTimeSelected = viewModel::onTimeSelected,
            onDismiss = { viewModel.onTimePickerVisibilityChanged(false) },
        )
    }
}

@Composable
private fun screenTitle() {
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    Text(
        text = stringResource(R.string.manual_glucose_title),
        style = typography.title,
        modifier = Modifier.semantics { heading() },
    )
}

@Composable
private fun savedAnnouncementCount(effects: Flow<ManualGlucoseUiEffect>): Int {
    var announces by remember { mutableIntStateOf(0) }
    LaunchedEffect(effects) {
        effects.collect { effect ->
            if (effect is ManualGlucoseUiEffect.Saved) announces += 1
        }
    }
    return announces
}

@Composable
private fun savedConfirmationVisible(announces: Int): Boolean {
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(announces) {
        if (announces > 0) {
            visible = true
            delay(SAVED_ANNOUNCEMENT_VISIBLE_MS)
            visible = false
        }
    }
    return visible
}

@Composable
private fun savedConfirmation() {
    Text(
        text = stringResource(R.string.manual_glucose_saved),
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
    )
}

@Composable
private fun composerSnackbarHost(effects: Flow<ComposerUiEffect>): SnackbarHostState {
    val hostState = remember { SnackbarHostState() }
    val savedText = stringResource(R.string.composer_saved)
    LaunchedEffect(effects, savedText) {
        effects.collect { effect ->
            if (effect is ComposerUiEffect.Saved) {
                hostState.showSnackbar(message = savedText, duration = SnackbarDuration.Short)
            }
        }
    }
    return hostState
}
