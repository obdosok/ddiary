package com.ddiary.ui.full.model

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.ddiary.ui.R as CoreR
import com.ddiary.ui.full.R
import com.ddiary.ui.theme.DdiaryColors
import com.ddiary.ui.theme.DdiaryDimensions
import com.ddiary.ui.theme.DdiaryTypography

/** The weight, ISF, carb factor or timing dialog (UI spec 0019 section 4); [model] gives the "Default now" line. */
@Composable
internal fun modelParametersDialog(
    dialog: ModelDialogState,
    model: ModelParametersModel?,
    actions: ModelParametersActions,
) {
    Dialog(onDismissRequest = actions.onCancel) {
        modelParametersDialogContent(dialog, model, actions)
    }
}

@Composable
internal fun modelParametersDialogContent(
    dialog: ModelDialogState,
    model: ModelParametersModel?,
    actions: ModelParametersActions,
) {
    val colors = DdiaryColors.from(MaterialTheme.colorScheme)
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Column(
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .padding(DdiaryDimensions.space6),
            verticalArrangement = Arrangement.spacedBy(DdiaryDimensions.space3),
        ) {
            Text(text = dialogTitle(dialog, model), style = typography.title)
            if (dialog.saveFailed) {
                Text(
                    text = stringResource(R.string.model_params_save_failed),
                    style = typography.body,
                    color = colors.validationError,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
            dialogFields(dialog, actions)
            defaultLine(dialog, model)
            dialogButtons(dialog, actions)
        }
    }
}

@Composable
private fun dialogTitle(dialog: ModelDialogState, model: ModelParametersModel?): String =
    when (val target = dialog.target) {
        ModelDialogTarget.Weight -> stringResource(R.string.model_params_weight)
        ModelDialogTarget.Isf -> stringResource(R.string.model_params_isf)
        ModelDialogTarget.CarbFactor -> stringResource(R.string.model_params_carb_factor)
        is ModelDialogTarget.Emptying -> emptyingLabel(target.kind)
        is ModelDialogTarget.Timing ->
            model?.timings?.firstOrNull { it.insulinId == target.insulinId }?.name ?: target.insulinId
    }

/** The current default as plain text under the fields; the weight dialog has none. */
@Composable
private fun defaultLine(dialog: ModelDialogState, model: ModelParametersModel?) {
    val colors = DdiaryColors.from(MaterialTheme.colorScheme)
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    val text = when (val target = dialog.target) {
        ModelDialogTarget.Weight -> return
        ModelDialogTarget.Isf -> convertedDefault(model?.isfDefaultMgDl, dialog, ConvertedKind.ISF)
        ModelDialogTarget.CarbFactor ->
            convertedDefault(model?.carbFactorDefaultMgDl, dialog, ConvertedKind.CARB_FACTOR)
        is ModelDialogTarget.Emptying -> model?.let { emptyingDefault(it, target.kind) }
            ?: stringResource(R.string.model_params_no_default_now)
        is ModelDialogTarget.Timing -> model?.timings?.firstOrNull { it.insulinId == target.insulinId }
            ?.let { defaultNow(timingText(it.defaultPeakMinutes, it.defaultDurationMinutes)) }
            ?: stringResource(R.string.model_params_no_default_now)
    }
    Text(text = text, style = typography.body, color = colors.glucoseUnit)
}

@Composable
private fun emptyingDefault(model: ModelParametersModel, kind: EmptyingKind): String =
    defaultNow(emptyingValueText(kind, emptyingRow(model, kind).defaultValue))

@Composable
private fun convertedDefault(mgDl: Double?, dialog: ModelDialogState, kind: ConvertedKind): String =
    if (mgDl == null) {
        stringResource(R.string.model_params_no_default_now)
    } else {
        defaultNow(convertedValueText(mgDl, dialog.unit, kind))
    }

@Composable
private fun defaultNow(value: String): String = stringResource(R.string.model_params_default_now, value)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun dialogButtons(dialog: ModelDialogState, actions: ModelParametersActions) {
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    val buttonModifier = Modifier.heightIn(min = DdiaryDimensions.minTouchTarget)
    val clearRes = if (dialog.target == ModelDialogTarget.Weight) {
        R.string.model_params_clear
    } else {
        R.string.model_params_use_default
    }
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(DdiaryDimensions.space2, Alignment.End),
    ) {
        TextButton(onClick = actions.onClearOrUseDefault, enabled = !dialog.saving, modifier = buttonModifier) {
            Text(text = stringResource(clearRes), style = typography.label)
        }
        TextButton(onClick = actions.onCancel, enabled = !dialog.saving, modifier = buttonModifier) {
            Text(text = stringResource(CoreR.string.common_cancel), style = typography.label)
        }
        TextButton(onClick = actions.onSave, enabled = !dialog.saving, modifier = buttonModifier) {
            if (dialog.saving) {
                Box(
                    modifier = Modifier
                        .padding(end = DdiaryDimensions.space2)
                        .size(PROGRESS_DOT)
                        .background(MaterialTheme.colorScheme.primary, CircleShape),
                )
            }
            Text(text = stringResource(CoreR.string.common_save), style = typography.label)
        }
    }
}

private val PROGRESS_DOT = 8.dp
