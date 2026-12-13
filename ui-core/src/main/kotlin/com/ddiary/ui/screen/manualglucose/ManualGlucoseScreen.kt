package com.ddiary.ui.screen.manualglucose

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ddiary.ui.R
import com.ddiary.ui.theme.DdiaryColors
import com.ddiary.ui.theme.DdiaryDimensions
import com.ddiary.ui.theme.DdiaryTypography
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow

private const val SAVED_ANNOUNCEMENT_VISIBLE_MS = 4_000L

/**
 * Manual Glucose Entry & List screen (docs/specs/ui/0001-manual-glucose.md).
 *
 * The entry is an object with an `invoke` operator so call sites read `ManualGlucoseScreen(viewModel)`.
 */
object ManualGlucoseScreen {
    @Composable
    operator fun invoke(viewModel: ManualGlucoseViewModel) {
        val state by viewModel.state.collectAsStateWithLifecycle()
        val savedAnnounces = savedAnnouncementCount(viewModel.effects)
        val savedVisible = savedConfirmationVisible(savedAnnounces)
        val colors = DdiaryColors.from(MaterialTheme.colorScheme)
        Surface(modifier = Modifier.fillMaxSize(), color = colors.screenBackground) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(DdiaryDimensions.screenPadding),
                verticalArrangement = Arrangement.spacedBy(DdiaryDimensions.fieldSpacing),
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
}

@Composable
private fun screenTitle() {
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    Text(
        text = stringResource(R.string.manual_glucose_title),
        style = typography.screenTitle,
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
