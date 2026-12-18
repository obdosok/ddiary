package com.ddiary.ui.screen.composer

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import com.ddiary.ui.R
import com.ddiary.ui.theme.DdiaryDimensions
import com.ddiary.ui.theme.DdiaryTypography

private const val PART_FACTOR = 1.0
private const val TOTALS_SEPARATOR = " · "

private const val VALUE_START = '\u0001'
private const val VALUE_END = '\u0002'

/** One compact totals line: optional whole-meal factor, bold total macros with kcal, and the formula. */
@Composable
internal fun mealTotalsBar(state: MealFormUiState) {
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    val locale = LocalConfiguration.current.locales[0]
    val formatter = remember(locale) { MealNumberFormatter(locale) }
    val totals = state.totalMacros
    fun marked(value: Double) = "$VALUE_START${formatter.formatWhole(value)}$VALUE_END"
    val totalText = stringResource(
        R.string.meal_totals,
        marked(totals.carbsGrams),
        marked(totals.proteinGrams),
        marked(totals.fatGrams),
        marked(totals.kcal),
    )
    val formula = stringResource(R.string.meal_totals_formula)
    val body = "$totalText $formula"
    val text = if (state.portionFactor != PART_FACTOR) {
        stringResource(R.string.meal_totals_factor, formatter.formatCount(state.portionFactor)) +
            TOTALS_SEPARATOR + body
    } else {
        body
    }
    Text(
        text = boldMarkedValues(text),
        style = typography.meta,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = DdiaryDimensions.space1),
    )
}

private fun boldMarkedValues(text: String): AnnotatedString = buildAnnotatedString {
    var bold = false
    text.forEach { char ->
        when (char) {
            VALUE_START -> {
                bold = true
                pushStyle(SpanStyle(fontWeight = FontWeight.Bold))
            }
            VALUE_END -> if (bold) {
                bold = false
                pop()
            }
            else -> append(char)
        }
    }
}
