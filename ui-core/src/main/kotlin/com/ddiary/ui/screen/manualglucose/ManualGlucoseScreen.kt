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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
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
 * The entry is an object with an `invoke` operator so call sites read `ManualGlucoseScreen(viewModel)`
 * while detekt 1.23.8 keeps its lowercase function-name rule.
 */
object ManualGlucoseScreen {
    @Composable
    operator fun invoke(viewModel: ManualGlucoseViewModel) {
        val state by viewModel.state.collectAsStateWithLifecycle()
        val savedVisible = savedAnnouncementVisible(viewModel.effects)
        var datePickerVisible by rememberSaveable { mutableStateOf(false) }
        var timePickerVisible by rememberSaveable { mutableStateOf(false) }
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
                        onOpenDatePicker = { datePickerVisible = true },
                        onOpenTimePicker = { timePickerVisible = true },
                    )
                }
                item { savedConfirmation(visible = savedVisible) }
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
        if (datePickerVisible) {
            datePickerDialog(
                initialDate = state.selectedDate,
                onDateSelected = { date ->
                    viewModel.onDateSelected(date)
                    datePickerVisible = false
                },
                onDismiss = { datePickerVisible = false },
            )
        }
        if (timePickerVisible) {
            timePickerDialog(
                initialTime = state.selectedTime,
                onTimeSelected = { time ->
                    viewModel.onTimeSelected(time)
                    timePickerVisible = false
                },
                onDismiss = { timePickerVisible = false },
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
private fun savedConfirmation(visible: Boolean) {
    Text(
        text = if (visible) stringResource(R.string.manual_glucose_saved) else "",
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
    )
}

@Composable
private fun savedAnnouncementVisible(effects: Flow<ManualGlucoseUiEffect>): Boolean {
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(effects) {
        effects.collect { effect ->
            if (effect is ManualGlucoseUiEffect.Saved) visible = true
        }
    }
    LaunchedEffect(visible) {
        if (visible) {
            delay(SAVED_ANNOUNCEMENT_VISIBLE_MS)
            visible = false
        }
    }
    return visible
}
