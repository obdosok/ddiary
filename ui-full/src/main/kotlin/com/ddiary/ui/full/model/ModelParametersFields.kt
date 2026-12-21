package com.ddiary.ui.full.model

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import com.ddiary.ui.full.R
import com.ddiary.ui.full.settings.rememberGlucoseFormatter
import com.ddiary.ui.theme.DdiaryColors
import com.ddiary.ui.theme.DdiaryDimensions
import com.ddiary.ui.theme.DdiaryTypography

private class NumberFieldSpec(
    val label: String,
    val value: String,
    val error: ModelFieldError?,
    val onChange: (String) -> Unit,
    val suffix: String? = null,
    val keyboardType: KeyboardType = KeyboardType.Decimal,
)

@Composable
internal fun dialogFields(dialog: ModelDialogState, actions: ModelParametersActions) {
    val unitLabel = rememberGlucoseFormatter().formatUnit(dialog.unit)
    val enabled = !dialog.saving
    when (dialog.target) {
        is ModelDialogTarget.Timing -> {
            val peak = NumberFieldSpec(
                label = stringResource(R.string.model_params_peak),
                value = dialog.text,
                error = dialog.error,
                onChange = actions.onTextChanged,
            )
            val duration = NumberFieldSpec(
                label = stringResource(R.string.model_params_duration),
                value = dialog.durationText,
                error = dialog.durationError,
                onChange = actions.onDurationChanged,
            )
            numberField(peak, enabled)
            numberField(duration, enabled)
        }
        is ModelDialogTarget.Emptying -> numberField(
            NumberFieldSpec(
                label = emptyingLabel(dialog.target.kind),
                value = dialog.text,
                error = dialog.error,
                onChange = actions.onTextChanged,
                suffix = stringResource(
                    if (dialog.target.kind == EmptyingKind.SOLID_LAG) {
                        R.string.model_params_emptying_lag_unit
                    } else {
                        R.string.model_params_emptying_rate_unit
                    },
                ),
                keyboardType = KeyboardType.Number,
            ),
            enabled,
        )
        ModelDialogTarget.Weight -> numberField(
            NumberFieldSpec(
                label = stringResource(R.string.model_params_weight),
                value = dialog.text,
                error = dialog.error,
                onChange = actions.onTextChanged,
                suffix = stringResource(R.string.model_params_weight_unit),
            ),
            enabled,
        )
        ModelDialogTarget.Isf, ModelDialogTarget.CarbFactor -> numberField(
            NumberFieldSpec(
                label = dialogLabel(dialog.target),
                value = dialog.text,
                error = dialog.error,
                onChange = actions.onTextChanged,
                suffix = unitLabel,
            ),
            enabled,
        )
    }
}

@Composable
private fun dialogLabel(target: ModelDialogTarget): String = stringResource(
    if (target == ModelDialogTarget.Isf) R.string.model_params_isf else R.string.model_params_carb_factor,
)

@Composable
private fun numberField(spec: NumberFieldSpec, enabled: Boolean) {
    val colors = DdiaryColors.from(MaterialTheme.colorScheme)
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    OutlinedTextField(
        value = spec.value,
        onValueChange = spec.onChange,
        label = { Text(text = spec.label) },
        suffix = spec.suffix?.let { { Text(text = it) } },
        singleLine = true,
        enabled = enabled,
        isError = spec.error != null,
        supportingText = spec.error?.let {
            {
                Text(
                    text = stringResource(errorRes(it)),
                    style = typography.meta,
                    color = colors.validationError,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
        },
        keyboardOptions = KeyboardOptions(keyboardType = spec.keyboardType),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = DdiaryDimensions.minTouchTarget),
    )
}

private fun errorRes(error: ModelFieldError): Int = when (error) {
    ModelFieldError.WEIGHT_RANGE -> R.string.model_params_weight_invalid
    ModelFieldError.NOT_POSITIVE -> R.string.model_params_value_invalid
    ModelFieldError.TIMING_ORDER -> R.string.model_params_timing_invalid
    ModelFieldError.SOLID_RATE_RANGE -> R.string.model_params_emptying_solid_invalid
    ModelFieldError.LIQUID_RATE_RANGE -> R.string.model_params_emptying_liquid_invalid
    ModelFieldError.SOLID_LAG_RANGE -> R.string.model_params_emptying_lag_invalid
}
