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

/** Past-meal rows then component rows below the description field (UI spec 0003 "What did you eat"). */
@Composable
internal fun mealSuggestionRows(suggestions: MealSuggestionsState, enabled: Boolean, controller: MealFormController) {
    val formatter = rememberMealFormatter()
    Column {
        suggestions.meals.forEach { record ->
            // Carbs are shown only when the record has them; a meal without them is not offered as "0 g".
            val carbs = record.carbsGrams ?: return@forEach
            suggestionRow(
                title = record.suggestionTitle(),
                subtitle = stringResource(R.string.meal_suggestion_meal, formatter.formatWhole(carbs)),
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
    val macros = macrosLine(suggestionMacros(component, formatter))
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

/** The numbers on a component row's macros line, already in the row's basis and formatted for display only. */
internal sealed interface SuggestionMacros {
    /** A `g` component: per 100 g. */
    data class Per100g(val carbs: String, val protein: String, val fat: String) : SuggestionMacros

    /** Any other unit: per one unit, with the unit's grams when known. */
    data class PerUnit(
        val unit: NaturalUnit,
        val grams: String?,
        val carbs: String,
        val protein: String,
        val fat: String,
    ) : SuggestionMacros
}

/** Pure line data for a component row (UI spec 0003); display rounding only, a pick copies exact values. */
internal fun suggestionMacros(component: MealComponent, formatter: MealNumberFormatter): SuggestionMacros {
    val macros = component.macrosPerUnit
    return if (component.naturalUnit == NaturalUnit.G) {
        // A gram is its own unit: the shared conversion runs with grams per unit 1.
        SuggestionMacros.Per100g(
            carbs = formatter.per100(macros.carbsGrams),
            protein = formatter.per100(macros.proteinGrams),
            fat = formatter.per100(macros.fatGrams),
        )
    } else {
        SuggestionMacros.PerUnit(
            unit = component.naturalUnit,
            grams = component.gramsPerUnit?.let { formatter.formatCount(it) },
            carbs = formatter.formatMacro(macros.carbsGrams),
            protein = formatter.formatMacro(macros.proteinGrams),
            fat = formatter.formatMacro(macros.fatGrams),
        )
    }
}

private fun MealNumberFormatter.per100(perUnit: Double): String =
    formatMacro(checkNotNull(shownMacro(perUnit, grams = 1.0, per100 = true)))

@Composable
private fun macrosLine(macros: SuggestionMacros): String = when (macros) {
    is SuggestionMacros.Per100g ->
        stringResource(R.string.meal_macros_line_100g, macros.carbs, macros.protein, macros.fat)
    is SuggestionMacros.PerUnit -> {
        val unit = naturalUnitLabel(macros.unit)
        val grams = macros.grams
        if (grams != null) {
            stringResource(R.string.meal_macros_line_unit, unit, grams, macros.carbs, macros.protein, macros.fat)
        } else {
            stringResource(R.string.meal_macros_line_unit_no_grams, unit, macros.carbs, macros.protein, macros.fat)
        }
    }
}

private fun MealRecord.suggestionTitle(): String =
    text.ifBlank { components.joinToString(", ") { it.name } }
