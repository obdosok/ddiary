package com.ddiary.ui.screen.composer

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import com.ddiary.ui.R
import com.ddiary.ui.theme.DdiaryDimensions
import com.ddiary.ui.theme.DdiaryTypography

private const val PART_FACTOR = 1.0
private const val TOTALS_SEPARATOR = " · "

/** One-text totals bar: optional whole-meal factor, total macros with kcal, and the formula. */
@Composable
internal fun mealTotalsBar(state: MealFormUiState) {
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    val locale = LocalConfiguration.current.locales[0]
    val formatter = remember(locale) { MealNumberFormatter(locale) }
    val totals = state.totalMacros
    val totalText = stringResource(
        R.string.meal_totals,
        formatter.formatWhole(totals.carbsGrams),
        formatter.formatWhole(totals.proteinGrams),
        formatter.formatWhole(totals.fatGrams),
        formatter.formatWhole(totals.kcal),
    )
    val formula = stringResource(R.string.meal_totals_formula)
    val body = "$totalText $formula"
    val text = if (state.portionFactor != PART_FACTOR) {
        stringResource(R.string.meal_totals_factor, formatter.formatCount(state.portionFactor)) +
            TOTALS_SEPARATOR + body
    } else {
        body
    }
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = MaterialTheme.shapes.small,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(
            text = text,
            style = typography.body,
            modifier = Modifier.padding(DdiaryDimensions.space3),
        )
    }
}
