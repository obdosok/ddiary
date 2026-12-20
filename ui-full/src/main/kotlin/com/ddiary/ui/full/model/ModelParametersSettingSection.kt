package com.ddiary.ui.full.model

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.layout.Arrangement
import com.ddiary.ui.full.R
import com.ddiary.ui.screen.settings.settingsGroup
import com.ddiary.ui.theme.DdiaryColors
import com.ddiary.ui.theme.DdiaryDimensions
import com.ddiary.ui.theme.DdiaryTypography

/** Settings → "Profile and model" → "Model parameters" (UI spec 0019 section 1); [model] is null while it loads. */
@Composable
fun modelParametersSettingSection(model: ModelParametersModel?, onClick: () -> Unit) {
    val colors = DdiaryColors.from(MaterialTheme.colorScheme)
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    settingsGroup(heading = stringResource(R.string.model_params_section)) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = DdiaryDimensions.minTouchTarget)
                .clickable(role = Role.Button, onClick = onClick)
                .padding(vertical = DdiaryDimensions.space2)
                .semantics(mergeDescendants = true) {},
            verticalArrangement = Arrangement.spacedBy(DdiaryDimensions.space2),
        ) {
            Text(
                text = stringResource(R.string.model_params_title),
                style = typography.body,
                color = colors.glucoseValue,
            )
            if (model != null) {
                Text(text = summaryText(model), style = typography.meta, color = colors.glucoseUnit)
            }
        }
    }
}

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
