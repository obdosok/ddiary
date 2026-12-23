package com.ddiary.ui.screen.composer

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ddiary.ui.R
import com.ddiary.ui.theme.DdiaryColors
import com.ddiary.ui.theme.DdiaryDimensions
import com.ddiary.ui.theme.DdiaryTypography

internal const val MEAL_TOTAL_TAG = "meal_total"
private const val PART_FACTOR = 1.0
private const val ESTIMATE_MARK = "~"
private const val EMPTY_CARBS = "\u2014"
private val CARBS_SIZE = 26.sp
private val CARBS_LINE_HEIGHT = 32.sp
private val CARD_CORNER = 14.dp

/**
 * The pinned total, the head of the sheet (UI spec 0003 section 2a): carbs large, then protein, fat and kcal. With
 * no component that has values the carbs are "not set", never "0 g" from missing data.
 */
@Composable
internal fun mealTotalsBar(state: MealFormUiState) {
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    val formatter = rememberMealFormatter()
    val totals = state.totalMacros
    val hasValues = state.components.any { it.toMealComponentOrNull() != null }
    val estimate = state.hasAiComponent
    val number = { value: Double ->
        val text = formatter.formatWhole(value)
        if (estimate) ESTIMATE_MARK + text else text
    }
    Column(verticalArrangement = Arrangement.spacedBy(DdiaryDimensions.space1)) {
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainer,
            shape = RoundedCornerShape(CARD_CORNER),
            modifier = Modifier.fillMaxWidth().testTag(MEAL_TOTAL_TAG),
        ) {
            Column(modifier = Modifier.padding(DdiaryDimensions.space3)) {
                carbsLine(state, hasValues, formatter)
                if (hasValues && !state.ai.inFlight) {
                    Row(horizontalArrangement = Arrangement.spacedBy(DdiaryDimensions.space4)) {
                        macroNumber(number(totals.proteinGrams), R.string.meal_total_protein)
                        macroNumber(number(totals.fatGrams), R.string.meal_total_fat)
                        macroNumber(number(totals.kcal), R.string.meal_total_kcal)
                    }
                }
            }
        }
        totalNotes(state, estimate, formatter)
    }
}

/** The carbs, and for an AI estimate the words that say so. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun carbsLine(state: MealFormUiState, hasValues: Boolean, formatter: MealNumberFormatter) {
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    val carbs = formatter.formatWhole(state.totalMacros.carbsGrams)
    val isEstimate = hasValues && state.hasAiComponent && !state.ai.inFlight
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(DdiaryDimensions.space2),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = when {
                state.ai.inFlight -> EMPTY_CARBS
                !hasValues -> stringResource(R.string.meal_imported_carbs_not_set)
                isEstimate -> stringResource(R.string.ai_estimate_carbs, carbs)
                else -> stringResource(R.string.meal_summary_carbs_total, carbs)
            },
            style = typography.valueLarge.copy(fontSize = CARBS_SIZE, lineHeight = CARBS_LINE_HEIGHT),
            fontWeight = FontWeight.Bold,
        )
        if (isEstimate) {
            Text(
                text = stringResource(R.string.meal_total_ai_estimate),
                style = typography.meta,
                color = DdiaryColors.from(MaterialTheme.colorScheme).glucoseUnit,
            )
        }
    }
}

/** A number over its small label, read as one item. */
@Composable
private fun macroNumber(value: String, labelRes: Int) {
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    val colors = DdiaryColors.from(MaterialTheme.colorScheme)
    Column(
        modifier = Modifier.semantics(mergeDescendants = true) {},
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(text = value, style = typography.label)
        Text(text = stringResource(labelRes), style = typography.meta, color = colors.glucoseUnit)
    }
}

@Composable
private fun totalNotes(state: MealFormUiState, estimate: Boolean, formatter: MealNumberFormatter) {
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    val colors = DdiaryColors.from(MaterialTheme.colorScheme)
    state.ai.carbsBefore?.takeIf { estimate }?.let {
        Text(
            text = stringResource(R.string.ai_summary_was, formatter.formatWhole(it)),
            style = typography.meta,
            color = colors.glucoseUnit,
        )
    }
    if (state.portionFactor != PART_FACTOR) {
        Text(
            text = stringResource(R.string.meal_totals_factor, formatter.formatCount(state.portionFactor)),
            style = typography.meta,
            color = colors.glucoseUnit,
        )
    }
}
