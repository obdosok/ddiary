package com.ddiary.ui.screen.composer

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import com.ddiary.domain.activity.ActivityIntensity
import com.ddiary.domain.activity.ActivityType
import com.ddiary.ui.R
import com.ddiary.ui.theme.DdiaryColors
import com.ddiary.ui.theme.DdiaryDimensions
import com.ddiary.ui.theme.DdiaryTypography
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/**
 * Activity form of the composer sheet: type, duration, intensity and note
 * (docs/specs/ui/0018-activity-band-and-manual-activity.md section 2). It reads and shows no
 * glucose, trend or insulin value.
 */
@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
internal fun activityForm(
    state: ComposerUiState,
    validation: ActivityValidation,
    controller: ActivityFormController,
) {
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    val enabled = !state.activity.isSaving && !state.isDeleting
    val values = state.activity.values
    Column(verticalArrangement = Arrangement.spacedBy(DdiaryDimensions.space4)) {
        chipRow {
            ActivityType.entries.forEach { type ->
                FilterChip(
                    selected = values.type == type,
                    onClick = { controller.onTypeSelected(type) },
                    enabled = enabled,
                    modifier = Modifier.heightIn(min = DdiaryDimensions.minTouchTarget),
                    label = { Text(text = stringResource(type.labelRes), style = typography.label) },
                )
            }
        }
        durationSection(state, validation, controller, enabled)
        Text(text = stringResource(R.string.activity_intensity_label), style = typography.label)
        chipRow {
            ActivityIntensity.entries.forEach { intensity ->
                FilterChip(
                    selected = values.intensity == intensity,
                    onClick = { controller.onIntensitySelected(intensity) },
                    enabled = enabled,
                    modifier = Modifier.heightIn(min = DdiaryDimensions.minTouchTarget),
                    label = { Text(text = stringResource(intensity.labelRes), style = typography.label) },
                )
            }
        }
        val focusManager = LocalFocusManager.current
        OutlinedTextField(
            value = values.note,
            onValueChange = controller::onNoteChanged,
            modifier = Modifier.fillMaxWidth(),
            enabled = enabled,
            label = { Text(text = stringResource(R.string.activity_note_label)) },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
            singleLine = true,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun durationSection(
    state: ComposerUiState,
    validation: ActivityValidation,
    controller: ActivityFormController,
    enabled: Boolean,
) {
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    val colors = DdiaryColors.from(MaterialTheme.colorScheme)
    val focusManager = LocalFocusManager.current
    val values = state.activity.values
    val errorText = when (validation) {
        ActivityValidation.DurationOutOfRange -> stringResource(R.string.activity_error_duration)
        ActivityValidation.EndInFuture -> stringResource(R.string.activity_error_future)
        is ActivityValidation.Valid -> ""
    }
    Column(verticalArrangement = Arrangement.spacedBy(DdiaryDimensions.space2)) {
        Text(text = stringResource(R.string.activity_duration_label), style = typography.label)
        chipRow {
            ACTIVITY_DURATION_CHIPS.forEach { minutes ->
                FilterChip(
                    selected = values.durationText == minutes.toString(),
                    onClick = { controller.onDurationChipSelected(minutes) },
                    enabled = enabled,
                    modifier = Modifier.heightIn(min = DdiaryDimensions.minTouchTarget),
                    label = {
                        val label = stringResource(R.string.activity_duration_minutes, minutes)
                        Text(text = label, style = typography.label)
                    },
                )
            }
        }
        OutlinedTextField(
            value = values.durationText,
            onValueChange = controller::onDurationTextChanged,
            modifier = Modifier
                .fillMaxWidth()
                .semantics { if (errorText.isNotEmpty()) error(errorText) },
            enabled = enabled,
            label = { Text(text = stringResource(R.string.activity_duration_label)) },
            isError = errorText.isNotEmpty(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
            singleLine = true,
        )
        if (errorText.isNotEmpty()) {
            Text(
                text = errorText,
                color = colors.validationError,
                style = typography.meta,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
        } else if (validation is ActivityValidation.Valid) {
            Text(
                text = stringResource(R.string.activity_until, untilText(state, validation.minutes)),
                style = typography.meta,
                color = colors.glucoseUnit,
            )
        }
    }
}

@Composable
private fun untilText(state: ComposerUiState, minutes: Int): String {
    val locale = LocalConfiguration.current.locales[0]
    val end = state.time.selected.localDateTime().plusMinutes(minutes.toLong())
    return DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(locale).format(end)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun chipRow(content: @Composable () -> Unit) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(DdiaryDimensions.space2),
        verticalArrangement = Arrangement.spacedBy(DdiaryDimensions.space2),
    ) { content() }
}

internal val ActivityType.labelRes: Int
    get() = when (this) {
        ActivityType.WALKING -> R.string.activity_type_walking
        ActivityType.RUNNING -> R.string.activity_type_running
        ActivityType.CYCLING -> R.string.activity_type_cycling
        ActivityType.SWIMMING -> R.string.activity_type_swimming
        ActivityType.STRENGTH -> R.string.activity_type_strength
        ActivityType.INTERVAL -> R.string.activity_type_interval
        ActivityType.OTHER -> R.string.activity_type_other
    }

internal val ActivityIntensity.labelRes: Int
    get() = when (this) {
        ActivityIntensity.LIGHT -> R.string.activity_intensity_light
        ActivityIntensity.MODERATE -> R.string.activity_intensity_moderate
        ActivityIntensity.VIGOROUS -> R.string.activity_intensity_vigorous
    }
