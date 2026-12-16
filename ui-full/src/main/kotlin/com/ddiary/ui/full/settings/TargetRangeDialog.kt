package com.ddiary.ui.full.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import com.ddiary.domain.glucose.DisplayUnit
import com.ddiary.domain.glucose.GlucoseValue
import com.ddiary.insights.BoundError
import com.ddiary.insights.TargetRange
import com.ddiary.insights.TargetRangeCheck
import com.ddiary.insights.targetRangeDisplayBounds
import com.ddiary.ui.R as CoreR
import com.ddiary.ui.format.GlucoseFormatter
import com.ddiary.ui.full.R
import com.ddiary.ui.theme.DdiaryColors
import com.ddiary.ui.theme.DdiaryDimensions
import com.ddiary.ui.theme.DdiaryTypography

/** Target range dialog content (UI spec 0014 sections 2, 4 and 7). */
@Composable
internal fun targetRangeDialogContent(
    dialog: TargetRangeDialogState,
    actions: TargetRangeActions,
    modifier: Modifier = Modifier,
) {
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    val colors = DdiaryColors.from(MaterialTheme.colorScheme)
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Column(
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .padding(DdiaryDimensions.space6),
            verticalArrangement = Arrangement.spacedBy(DdiaryDimensions.space3),
        ) {
            Text(text = stringResource(R.string.full_target_range), style = typography.title)
            Text(
                text = stringResource(R.string.full_target_helper),
                style = typography.body,
                color = colors.glucoseUnit,
            )
            if (dialog.saveError) targetRangeSaveErrorBanner()
            targetRangeFields(dialog = dialog, actions = actions)
            targetRangeDialogButtons(dialog = dialog, actions = actions)
        }
    }
}

@Composable
private fun targetRangeFields(dialog: TargetRangeDialogState, actions: TargetRangeActions) {
    val invalid = dialog.validation as? TargetRangeCheck.Invalid
    targetRangeField(
        labelRes = R.string.full_target_low,
        value = dialog.lowText,
        error = invalid?.low,
        dialog = dialog,
        onValueChange = actions.onLowChanged,
    )
    targetRangeField(
        labelRes = R.string.full_target_high,
        value = dialog.highText,
        error = invalid?.high,
        dialog = dialog,
        onValueChange = actions.onHighChanged,
    )
    if (invalid?.orderError == true) {
        inlineError(text = stringResource(R.string.full_target_error_order))
    }
}

@Composable
private fun targetRangeField(
    labelRes: Int,
    value: String,
    error: BoundError?,
    dialog: TargetRangeDialogState,
    onValueChange: (String) -> Unit,
) {
    val formatter = rememberGlucoseFormatter()
    val bounds = targetRangeDisplayBounds(dialog.unit)
    val boundsText = stringResource(
        R.string.full_target_error_bounds,
        formatBound(bounds.start, dialog.unit, formatter),
        formatBound(bounds.endInclusive, dialog.unit, formatter),
    )
    val showBoundsError = error == BoundError.OUT_OF_BOUNDS ||
        (error == BoundError.MISSING && value.isNotBlank())
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(text = stringResource(labelRes)) },
        suffix = { Text(text = formatter.formatUnit(dialog.unit)) },
        singleLine = true,
        enabled = !dialog.saving,
        isError = showBoundsError,
        supportingText = if (showBoundsError) {
            { inlineError(text = boundsText) }
        } else {
            null
        },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = DdiaryDimensions.minTouchTarget),
    )
}

@Composable
private fun targetRangeDialogButtons(dialog: TargetRangeDialogState, actions: TargetRangeActions) {
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    val formatter = rememberGlucoseFormatter()
    val defaultRange = formatter.formatRange(
        TargetRange.DEFAULT.low.mgDl,
        TargetRange.DEFAULT.high.mgDl,
        dialog.unit,
    )
    val cancelFocus = remember { FocusRequester() }
    TextButton(
        onClick = actions.onReset,
        enabled = !dialog.saving,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = DdiaryDimensions.minTouchTarget),
    ) {
        Text(text = stringResource(R.string.full_target_reset, defaultRange), style = typography.label)
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(DdiaryDimensions.space2, Alignment.End),
    ) {
        TextButton(
            onClick = actions.onCancel,
            enabled = !dialog.saving,
            modifier = Modifier
                .heightIn(min = DdiaryDimensions.minTouchTarget)
                .focusRequester(cancelFocus),
        ) {
            Text(text = stringResource(CoreR.string.common_cancel), style = typography.label)
        }
        TextButton(
            onClick = actions.onSave,
            enabled = dialog.validation is TargetRangeCheck.Valid && !dialog.saving,
            modifier = Modifier.heightIn(min = DdiaryDimensions.minTouchTarget),
        ) {
            Text(text = stringResource(CoreR.string.common_save), style = typography.label)
        }
    }
    LaunchedEffect(cancelFocus) { cancelFocus.requestFocus() }
}

@Composable
private fun targetRangeSaveErrorBanner() {
    val colors = DdiaryColors.from(MaterialTheme.colorScheme)
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = colors.validationErrorContainer,
        shape = MaterialTheme.shapes.small,
    ) {
        Text(
            text = stringResource(R.string.full_target_save_error),
            style = typography.body,
            color = colors.validationErrorOnContainer,
            modifier = Modifier
                .padding(DdiaryDimensions.screenPadding)
                .semantics { liveRegion = LiveRegionMode.Polite },
        )
    }
}

@Composable
private fun inlineError(text: String) {
    val colors = DdiaryColors.from(MaterialTheme.colorScheme)
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    Text(
        text = text,
        style = typography.meta,
        color = colors.validationError,
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
    )
}

private fun formatBound(value: Double, unit: DisplayUnit, formatter: GlucoseFormatter): String =
    when (unit) {
        DisplayUnit.MG_DL -> formatter.formatValue(GlucoseValue.fromMgDl(value), unit)
        DisplayUnit.MMOL_L -> formatter.formatValue(GlucoseValue.fromMmolL(value), unit)
    }
