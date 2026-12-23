package com.ddiary.ui.screen.composer

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ddiary.domain.meal.MacroSource
import com.ddiary.ui.R
import com.ddiary.ui.theme.DdiaryColors
import com.ddiary.ui.theme.DdiaryDimensions
import com.ddiary.ui.theme.DdiaryTypography

private val ROW_HEIGHT = 52.dp
private const val AMOUNT_SEPARATOR = " × "
private const val META_SEPARATOR = " · "
private const val REMOVE_MARK = "\u2715"

/** The component totals an Added row shows: carbs always, protein, fat and sugars when known (T04.60, T10.89). */
internal data class MealRowTotals(
    val carbsGrams: Double?,
    val sugarsGrams: Double?,
    val proteinGrams: Double?,
    val fatGrams: Double?,
)

/** The two taps of an Added row. */
internal data class MealRowActions(val onOpen: () -> Unit, val onRemove: () -> Unit)

/** One row of the Added block: name, meta line, carbs and a remove button; a tap opens the component sheet. */
@Composable
internal fun mealComponentRow(
    draft: MealComponentDraft,
    errors: MealComponentErrors?,
    totals: MealRowTotals,
    enabled: Boolean,
    actions: MealRowActions,
) {
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    val colors = DdiaryColors.from(MaterialTheme.colorScheme)
    val formatter = rememberMealFormatter()
    val meta = mealRowMeta(draft, totals, formatter)
    val errorText = errors?.firstError()?.let { mealErrorMessage(it, formatter) }
    groupRow(modifier = Modifier.heightIn(min = ROW_HEIGHT), onClick = if (enabled) actions.onOpen else null) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = draft.nameText,
                style = typography.body,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = meta,
                style = typography.meta,
                color = colors.glucoseUnit,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            errorText?.let { inlineError(it, typography, colors) }
        }
        Text(
            text = totals.carbsGrams?.let { stringResource(draft.carbsRes(), formatter.formatWhole(it)) }
                ?: stringResource(R.string.meal_imported_carbs_not_set),
            style = typography.label,
            maxLines = 1,
        )
        val removeLabel = stringResource(R.string.meal_added_remove, draft.nameText)
        Box(
            modifier = Modifier
                .size(DdiaryDimensions.minTouchTarget)
                .semantics { contentDescription = removeLabel }
                .clickable(enabled = enabled, role = Role.Button, onClick = actions.onRemove),
            contentAlignment = Alignment.Center,
        ) {
            Text(text = REMOVE_MARK, style = typography.label, color = colors.glucoseUnit)
        }
    }
}

/** An AI estimate shows its carbs with "~" (UI spec 0003 section 9). */
private fun MealComponentDraft.carbsRes(): Int =
    if (macroSource == MacroSource.LLM) R.string.ai_estimate_carbs else R.string.meal_component_carbs

private fun MealComponentErrors.firstError(): MealValidationError? =
    name ?: count ?: grams ?: carbs ?: protein ?: fat ?: sugars ?: overWeight

@Composable
private fun mealRowMeta(
    draft: MealComponentDraft,
    totals: MealRowTotals,
    formatter: MealNumberFormatter,
): String {
    val grams = draft.gramsPerUnit?.takeIf { draft.showsGrams() && it.isFinite() && it > 0.0 }
    val amount = draft.countText + AMOUNT_SEPARATOR + naturalUnitLabel(draft.unit) +
        (grams?.let { " " + stringResource(R.string.meal_row_grams, formatter.formatCount(it)) }.orEmpty())
    val protein = totals.proteinGrams?.let { stringResource(R.string.meal_row_protein, formatter.formatWhole(it)) }
    val fat = totals.fatGrams?.let { stringResource(R.string.meal_row_fat, formatter.formatWhole(it)) }
    val sugars = totals.sugarsGrams?.let { stringResource(R.string.meal_row_sugars, formatter.formatWhole(it)) }
    val values = listOfNotNull(protein, fat, draft.texture?.let { mealTextureLabel(it) }, sugars)
    return (listOf(amount) + values + mealBadgeParts(draft))
        .joinToString(META_SEPARATOR)
}
