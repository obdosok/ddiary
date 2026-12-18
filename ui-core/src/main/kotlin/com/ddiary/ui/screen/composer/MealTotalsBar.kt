package com.ddiary.ui.screen.composer

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ddiary.ui.R
import com.ddiary.ui.theme.DdiaryColors
import com.ddiary.ui.theme.DdiaryDimensions
import com.ddiary.ui.theme.DdiaryTypography

internal const val MEAL_TOTAL_TAG = "meal_total"
private const val PART_FACTOR = 1.0
private const val EMPTY_CARBS = "\u2014"
private val CARBS_SIZE = 26.sp
private val CARBS_LINE_HEIGHT = 32.sp
private val CARD_CORNER = 14.dp

internal fun ComposerUiState.showsTotalCard(imeVisible: Boolean): Boolean =
    selectedTab == ComposerTab.MEAL && meal.components.isNotEmpty() && !meal.search.active && !imeVisible

/**
 * The pinned total card of the summary state (UI spec 0003 section 2a): carbs large, kcal small. With no component
 * that has values the carbs are "not set", never "0 g" from missing data.
 */
@Composable
internal fun mealTotalsBar(state: MealFormUiState) {
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    val colors = DdiaryColors.from(MaterialTheme.colorScheme)
    val formatter = rememberMealFormatter()
    val totals = state.totalMacros
    val hasValues = state.components.any { it.toMealComponentOrNull() != null }
    val estimate = state.hasAiComponent
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = RoundedCornerShape(CARD_CORNER),
        modifier = Modifier.fillMaxWidth().testTag(MEAL_TOTAL_TAG),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(DdiaryDimensions.space3),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = when {
                    state.ai.inFlight -> EMPTY_CARBS
                    !hasValues -> stringResource(R.string.meal_imported_carbs_not_set)
                    estimate -> stringResource(R.string.ai_estimate_carbs, formatter.formatWhole(totals.carbsGrams))
                    else -> stringResource(R.string.meal_summary_carbs_total, formatter.formatWhole(totals.carbsGrams))
                },
                style = typography.valueLarge.copy(fontSize = CARBS_SIZE, lineHeight = CARBS_LINE_HEIGHT),
                fontWeight = FontWeight.Bold,
            )
            if (hasValues && !state.ai.inFlight) {
                val kcal = stringResource(R.string.meal_summary_kcal, formatter.formatWhole(totals.kcal))
                Text(
                    text = if (estimate) "${stringResource(R.string.ai_summary_estimate)} · ~$kcal" else kcal,
                    style = typography.meta,
                    color = colors.glucoseUnit,
                )
            }
        }
    }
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
