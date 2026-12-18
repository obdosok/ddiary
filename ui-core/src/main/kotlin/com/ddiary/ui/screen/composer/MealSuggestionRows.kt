package com.ddiary.ui.screen.composer

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import com.ddiary.domain.meal.MacroSource
import com.ddiary.domain.meal.MealComponent
import com.ddiary.domain.meal.MealRecord
import com.ddiary.domain.meal.NaturalUnit
import com.ddiary.ui.R
import com.ddiary.ui.theme.DdiaryColors
import com.ddiary.ui.theme.DdiaryTypography

/** Past-meal rows then component rows below the description field, in the group style (UI spec 0003 section 2a). */
@Composable
internal fun mealSuggestionRows(suggestions: MealSuggestionsState, enabled: Boolean, controller: MealFormController) {
    val formatter = rememberMealFormatter()
    Column {
        suggestions.meals.forEach { record ->
            // Carbs are shown only when the record has them; a meal without them is not offered as "0 g".
            val carbs = record.carbsGrams ?: return@forEach
            groupDivider()
            suggestionRow(
                content = SuggestionRowContent(
                    title = record.suggestionTitle(),
                    subtitle = stringResource(R.string.meal_suggestion_meal, formatter.formatWhole(carbs)),
                    highlight = suggestions.query,
                    trailing = stringResource(R.string.meal_component_carbs, formatter.formatWhole(carbs)),
                ),
                enabled = enabled,
                onClick = { controller.onMealSuggestionPicked(record) },
            )
        }
        suggestions.components.forEach { component ->
            groupDivider()
            componentSuggestionRow(
                component = component,
                match = ResultMatch(formatter, highlight = suggestions.query, showSource = true),
                enabled = enabled,
            ) { controller.onComponentSuggestionPicked(component) }
        }
    }
}

/** How a component result is drawn: number formatting, the bold match, and whether the meta line names the source. */
internal data class ResultMatch(val formatter: MealNumberFormatter, val highlight: String, val showSource: Boolean)

/**
 * One component result, shared by the description suggestions and the "+ Component" search. The search lists
 * its results under source captions, so it leaves the source out of the meta line (`showSource` false).
 */
@Composable
internal fun componentSuggestionRow(
    component: MealComponent,
    match: ResultMatch,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val macros = suggestionMacros(component, match.formatter)
    val line = macrosLine(macros)
    val subtitle = when {
        !match.showSource -> line
        component.macroSource == MacroSource.LIBRARY -> stringResource(R.string.meal_suggestion_library, line)
        else -> stringResource(R.string.meal_suggestion_history, line)
    }
    suggestionRow(
        content = SuggestionRowContent(
            title = component.name,
            subtitle = subtitle,
            highlight = match.highlight,
            trailing = stringResource(R.string.meal_component_carbs, macros.carbs),
        ),
        enabled = enabled,
        onClick = onClick,
    )
}

@Composable
internal fun rememberMealFormatter(): MealNumberFormatter {
    val locale = LocalConfiguration.current.locales[0]
    return remember(locale) { MealNumberFormatter(locale) }
}

/** One result row of a group: title with the matched part in bold, meta line, carbs on the right. */
@Composable
internal fun suggestionRow(content: SuggestionRowContent, enabled: Boolean, onClick: () -> Unit) {
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    val colors = DdiaryColors.from(MaterialTheme.colorScheme)
    groupRow(modifier = Modifier.clickable(enabled = enabled, role = Role.Button, onClick = onClick)) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = boldMatch(content.title, content.highlight), style = typography.body)
            content.subtitle?.let { Text(text = it, style = typography.meta, color = colors.glucoseUnit) }
        }
        content.trailing?.let { Text(text = it, style = typography.label, maxLines = 1) }
    }
}

/** [text] with the first case-insensitive occurrence of [query] in bold; display only. */
internal fun boldMatch(text: String, query: String): AnnotatedString = buildAnnotatedString {
    val needle = query.trim()
    val at = if (needle.isEmpty()) -1 else text.indexOf(needle, ignoreCase = true)
    if (at < 0) {
        append(text)
    } else {
        append(text.substring(0, at))
        withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(text.substring(at, at + needle.length)) }
        append(text.substring(at + needle.length))
    }
}

/** The numbers on a component row's macros line, already in the row's basis and formatted for display only. */
internal sealed interface SuggestionMacros {
    val carbs: String

    /** A `g` component: per 100 g. */
    data class Per100g(override val carbs: String, val protein: String, val fat: String) : SuggestionMacros

    /** Any other unit: per one unit, with the unit's grams when known. */
    data class PerUnit(
        val unit: NaturalUnit,
        val grams: String?,
        override val carbs: String,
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
