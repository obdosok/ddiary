package com.ddiary.ui.full.model

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.ddiary.ui.full.R

/** The summary of the "Forecast and model" start row (UI spec 0019 section 1); empty while [model] loads. */
@Composable
fun modelParametersSummary(model: ModelParametersModel?): String = if (model == null) "" else summaryText(model)

@Composable
private fun summaryText(model: ModelParametersModel): String {
    if (model.bodyWeightKg == null) return stringResource(R.string.model_params_summary_no_weight)
    return stringResource(
        R.string.model_params_summary,
        originWord(model.isf?.origin),
        originWord(model.carbFactor?.origin),
    )
}

@Composable
private fun originWord(origin: ModelOrigin?): String = stringResource(
    when (origin) {
        ModelOrigin.DEFAULT -> R.string.model_params_summary_default
        ModelOrigin.MANUAL -> R.string.model_params_summary_manual
        null -> R.string.model_params_summary_none
    },
)
