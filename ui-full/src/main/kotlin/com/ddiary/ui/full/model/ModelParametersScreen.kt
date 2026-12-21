package com.ddiary.ui.full.model

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import com.ddiary.domain.glucose.DisplayUnit
import com.ddiary.ui.full.R
import com.ddiary.ui.theme.DdiaryColors
import com.ddiary.ui.theme.DdiaryDimensions
import com.ddiary.ui.theme.DdiaryTypography

/** Model parameters screen (UI spec 0019): caveat, notice, the three value rows and one row per bolus insulin. */
@Composable
fun modelParametersScreen(
    state: ModelParametersUiState,
    unit: DisplayUnit,
    actions: ModelParametersActions,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(),
) {
    val colors = DdiaryColors.from(MaterialTheme.colorScheme)
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    val model = state.model
    Surface(modifier = modifier.fillMaxSize(), color = colors.screenBackground) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(contentPadding)
                .verticalScroll(rememberScrollState())
                .padding(DdiaryDimensions.screenPadding),
            verticalArrangement = Arrangement.spacedBy(DdiaryDimensions.space2),
        ) {
            Text(
                text = stringResource(R.string.model_params_title),
                style = typography.title,
                color = colors.glucoseValue,
                modifier = Modifier.semantics { heading() },
            )
            Text(
                text = stringResource(R.string.model_params_caveat),
                style = typography.body,
                color = colors.glucoseValue,
                modifier = Modifier.semantics { heading() },
            )
            if (model != null && model.carbFactor == null) {
                Text(
                    text = stringResource(R.string.model_params_no_carb_factor),
                    style = typography.body,
                    color = colors.glucoseUnit,
                )
            }
            when {
                model != null -> modelRows(model, unit, actions)
                state.loadFailed -> loadFailure(actions.onRetry)
                else -> loadingRows()
            }
        }
    }
    state.dialog?.let { dialog -> modelParametersDialog(dialog, state.model, actions) }
}

@Composable
private fun modelRows(model: ModelParametersModel, unit: DisplayUnit, actions: ModelParametersActions) {
    val input = rememberModelInput()
    valueRow(
        label = stringResource(R.string.model_params_weight),
        value = model.bodyWeightKg?.let { stringResource(R.string.model_params_weight_value, input.weightText(it)) }
            ?: stringResource(R.string.model_params_not_set),
        origin = null,
        onClick = actions.onWeightClick,
    )
    valueRow(
        label = stringResource(R.string.model_params_isf),
        value = model.isf?.let { convertedValueText(it.mgDl, unit, ConvertedKind.ISF) },
        origin = originText(model.isf?.origin, R.string.model_params_origin_isf_default, R.string.model_params_no_isf),
        onClick = actions.onIsfClick,
    )
    valueRow(
        label = stringResource(R.string.model_params_carb_factor),
        value = model.carbFactor?.let { convertedValueText(it.mgDl, unit, ConvertedKind.CARB_FACTOR) },
        origin = originText(
            model.carbFactor?.origin,
            R.string.model_params_origin_carb_default,
            R.string.model_params_no_carb,
        ),
        onClick = actions.onCarbFactorClick,
    )
    EmptyingKind.entries.forEach { kind ->
        val row = emptyingRow(model, kind)
        valueRow(
            label = emptyingLabel(kind),
            value = emptyingValueText(kind, row.value),
            origin = originText(
                row.origin,
                R.string.model_params_emptying_origin_default,
                R.string.model_params_not_set,
            ),
            onClick = { actions.onEmptyingClick(kind) },
        )
    }
    model.timings.forEach { row ->
        valueRow(
            label = row.name,
            value = timingText(row.peakMinutes, row.durationMinutes),
            origin = originText(row.origin, R.string.model_params_origin_timing_default, R.string.model_params_not_set),
            onClick = { actions.onTimingClick(row.insulinId) },
        )
    }
}

@Composable
private fun loadingRows() {
    listOf(R.string.model_params_weight, R.string.model_params_isf, R.string.model_params_carb_factor).forEach {
        valueRow(stringResource(it), stringResource(R.string.model_params_loading), origin = null, onClick = null)
    }
}

@Composable
private fun loadFailure(onRetry: () -> Unit) {
    val colors = DdiaryColors.from(MaterialTheme.colorScheme)
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    Text(
        text = stringResource(R.string.model_params_load_failed),
        style = typography.body,
        color = colors.validationError,
    )
    TextButton(onClick = onRetry, modifier = Modifier.heightIn(min = DdiaryDimensions.minTouchTarget)) {
        Text(text = stringResource(R.string.model_params_retry), style = typography.label)
    }
}

/** One row read as one sentence: label, value, then the origin as text under them. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun valueRow(label: String, value: String?, origin: String?, onClick: (() -> Unit)?) {
    val colors = DdiaryColors.from(MaterialTheme.colorScheme)
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    val interactive = if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = DdiaryDimensions.minTouchTarget)
            .then(interactive)
            .semantics(mergeDescendants = true) {},
    ) {
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalArrangement = Arrangement.spacedBy(DdiaryDimensions.space2),
        ) {
            Box(modifier = Modifier.heightIn(min = DdiaryDimensions.minTouchTarget), Alignment.CenterStart) {
                Text(text = label, style = typography.body, color = colors.glucoseValue)
            }
            value?.let {
                Box(modifier = Modifier.heightIn(min = DdiaryDimensions.minTouchTarget), Alignment.CenterEnd) {
                    Text(text = it, style = typography.body, color = colors.glucoseUnit)
                }
            }
        }
        origin?.let { Text(text = it, style = typography.meta, color = colors.glucoseUnit) }
    }
}
