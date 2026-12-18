package com.ddiary.ui.screen.composer

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.ddiary.ui.R
import com.ddiary.ui.theme.DdiaryColors
import com.ddiary.ui.theme.DdiaryDimensions
import com.ddiary.ui.theme.DdiaryTypography
import java.util.Locale

private const val PART_FACTOR = 1.0
private val CARBS_SIZE = 26.sp
private val CARBS_LINE_HEIGHT = 32.sp

/**
 * The footer summary (UI spec 0003 section 2a): CARBS with the value large, protein, fat and kcal small on the
 * right. With no component that has values the carbs are "not set", never "0 g" from missing data.
 */
@Composable
internal fun mealTotalsBar(state: MealFormUiState) {
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    val colors = DdiaryColors.from(MaterialTheme.colorScheme)
    val formatter = rememberMealFormatter()
    val totals = state.totalMacros
    val hasValues = state.components.any { it.toMealComponentOrNull() != null }
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = DdiaryDimensions.space1),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column {
            mealSectionLabel(stringResource(R.string.meal_summary_carbs_caption).uppercase(Locale.getDefault()))
            Text(
                text = if (hasValues) {
                    stringResource(R.string.meal_summary_carbs_value, formatter.formatWhole(totals.carbsGrams))
                } else {
                    stringResource(R.string.meal_imported_carbs_not_set)
                },
                style = typography.valueLarge.copy(fontSize = CARBS_SIZE, lineHeight = CARBS_LINE_HEIGHT),
                fontWeight = FontWeight.Bold,
            )
            if (state.portionFactor != PART_FACTOR) {
                Text(
                    text = stringResource(R.string.meal_totals_factor, formatter.formatCount(state.portionFactor)),
                    style = typography.meta,
                    color = colors.glucoseUnit,
                )
            }
        }
        if (hasValues) {
            Text(
                text = stringResource(
                    R.string.meal_summary_macros,
                    formatter.formatWhole(totals.proteinGrams),
                    formatter.formatWhole(totals.fatGrams),
                    formatter.formatWhole(totals.kcal),
                ),
                style = typography.meta,
                color = colors.glucoseUnit,
            )
        }
    }
}
