package com.ddiary.ui.screen.composer

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import com.ddiary.domain.meal.MacroSource
import com.ddiary.domain.meal.MealComponent
import com.ddiary.domain.meal.MealRecord
import com.ddiary.domain.meal.NaturalUnit
import com.ddiary.ui.R
import com.ddiary.ui.theme.DdiaryColors
import com.ddiary.ui.theme.DdiaryDimensions
import com.ddiary.ui.theme.DdiaryTypography

private const val GRAMS_PER_100 = 100.0

/** Past-meal rows then component rows below the description field (UI spec 0003 "What did you eat"). */
@Composable
internal fun mealSuggestionRows(suggestions: MealSuggestionsState, enabled: Boolean, controller: MealFormController) {
    val formatter = rememberMealFormatter()
    Column {
        suggestions.meals.forEach { record ->
            suggestionRow(
                title = record.suggestionTitle(),
                subtitle = stringResource(R.string.meal_suggestion_meal, formatter.formatWhole(record.carbsForRow())),
                enabled = enabled,
                onClick = { controller.onMealSuggestionPicked(record) },
            )
        }
        suggestions.components.forEach { component ->
            componentSuggestionRow(component, formatter, enabled) { controller.onComponentSuggestionPicked(component) }
        }
    }
}

/** One component result, shared by the description suggestions and the "+ Component" search. */
@Composable
internal fun componentSuggestionRow(
    component: MealComponent,
    formatter: MealNumberFormatter,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val macros = macrosLine(component, formatter)
    val subtitle = if (component.macroSource == MacroSource.LIBRARY) {
        stringResource(R.string.meal_suggestion_library, macros)
    } else {
        stringResource(R.string.meal_suggestion_history, macros)
    }
    suggestionRow(title = component.name, subtitle = subtitle, enabled = enabled, onClick = onClick)
}

@Composable
internal fun rememberMealFormatter(): MealNumberFormatter {
    val locale = LocalConfiguration.current.locales[0]
    return remember(locale) { MealNumberFormatter(locale) }
}

@Composable
internal fun suggestionRow(title: String, subtitle: String?, enabled: Boolean, onClick: () -> Unit) {
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    val colors = DdiaryColors.from(MaterialTheme.colorScheme)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = DdiaryDimensions.minTouchTarget)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = DdiaryDimensions.space2, vertical = DdiaryDimensions.space1),
    ) {
        Text(text = title, style = typography.body)
        subtitle?.let { Text(text = it, style = typography.meta, color = colors.glucoseUnit) }
    }
}

// Display rounding only: a pick copies the exact values.
@Composable
private fun macrosLine(component: MealComponent, formatter: MealNumberFormatter): String {
    val macros = component.macrosPerUnit
    return if (component.naturalUnit == NaturalUnit.G) {
        stringResource(
            R.string.meal_macros_line_100g,
            formatter.formatMacro(macros.carbsGrams * GRAMS_PER_100),
            formatter.formatMacro(macros.proteinGrams * GRAMS_PER_100),
            formatter.formatMacro(macros.fatGrams * GRAMS_PER_100),
        )
    } else {
        val grams = component.gramsPerUnit
        val unit = naturalUnitLabel(component.naturalUnit)
        val carbs = formatter.formatMacro(macros.carbsGrams)
        val protein = formatter.formatMacro(macros.proteinGrams)
        val fat = formatter.formatMacro(macros.fatGrams)
        if (grams != null) {
            stringResource(R.string.meal_macros_line_unit, unit, formatter.formatCount(grams), carbs, protein, fat)
        } else {
            stringResource(R.string.meal_macros_line_unit_no_grams, unit, carbs, protein, fat)
        }
    }
}

private fun MealRecord.suggestionTitle(): String =
    text.ifBlank { components.joinToString(", ") { it.name } }

private fun MealRecord.carbsForRow(): Double = carbsGrams ?: totalMacros.carbsGrams
