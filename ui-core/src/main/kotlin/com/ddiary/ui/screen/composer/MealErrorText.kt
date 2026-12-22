package com.ddiary.ui.screen.composer

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import com.ddiary.ui.R
import com.ddiary.ui.theme.DdiaryColors
import com.ddiary.ui.theme.DdiaryTypography

@Composable
internal fun inlineError(text: String, typography: DdiaryTypography, colors: DdiaryColors) {
    Text(
        text = text,
        color = colors.validationError,
        style = typography.meta,
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
    )
}

@Composable
internal fun mealErrorMessage(error: MealValidationError, formatter: MealNumberFormatter): String =
    when (error) {
        MealValidationError.NameRequired -> stringResource(R.string.meal_error_name)
        MealValidationError.NotANumber -> stringResource(R.string.meal_error_not_a_number)
        MealValidationError.NotPositive -> stringResource(R.string.meal_error_not_positive)
        MealValidationError.Negative -> stringResource(R.string.meal_error_negative)
        MealValidationError.SugarsAboveCarbs -> stringResource(R.string.meal_sugars_invalid)
        is MealValidationError.OverWeight ->
            stringResource(R.string.meal_error_over_weight, formatter.formatWhole(error.limitGrams))
    }
