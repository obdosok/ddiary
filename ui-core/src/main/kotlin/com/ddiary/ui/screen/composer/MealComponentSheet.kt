package com.ddiary.ui.screen.composer

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.ddiary.ui.R
import com.ddiary.ui.theme.DdiaryColors
import com.ddiary.ui.theme.DdiaryDimensions
import com.ddiary.ui.theme.DdiaryTypography

private const val MINUS_SIGN = "\u2212"
private const val PLUS_SIGN = "+"
private const val CHEVRON = "\u203A"
private const val SOURCE_SEPARATOR = " · "
private val COUNT_FIELD_WIDTH = 56.dp

/**
 * The component sheet: a page over the composer with "‹ Meal" and "Done", both returning to the meal with the edits
 * kept (UI spec 0003 section 2a). It reuses the [MealFormController] actions of the old inline editor.
 */
@Composable
internal fun ColumnScope.componentSheetPage(
    state: MealFormUiState,
    draft: MealComponentDraft,
    controller: MealFormController,
    enabled: Boolean,
) {
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    val errors = state.errors[draft.key]
    Row(verticalAlignment = Alignment.CenterVertically) {
        TextButton(onClick = controller::onComponentCollapsed) {
            Text(text = stringResource(R.string.meal_sheet_back), style = typography.label)
        }
        Text(
            text = draft.nameText,
            style = typography.title,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).semantics { heading() },
        )
        TextButton(onClick = controller::onComponentCollapsed) {
            Text(text = stringResource(R.string.meal_sheet_done), style = typography.label)
        }
    }
    Column(
        modifier = Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(DdiaryDimensions.space3),
    ) {
        nameGroup(draft, errors?.name, enabled, controller)
        amountGroup(draft, errors, enabled, controller)
        mealNutritionSection(draft, errors, enabled, controller)
        componentTotalsLine(state, draft)
        mealTextureRow(draft, enabled, controller)
        actionsGroup(draft, state.hasComponentFavourite(draft.nameText), enabled, controller)
    }
}

@Composable
private fun nameGroup(
    draft: MealComponentDraft,
    error: MealValidationError?,
    enabled: Boolean,
    controller: MealFormController,
) {
    val formatter = rememberMealFormatter()
    val errorText = error?.let { mealErrorMessage(it, formatter) }.orEmpty()
    val source = mealBadgeParts(draft).joinToString(SOURCE_SEPARATOR)
    formGroup(caption = stringResource(R.string.meal_name_caption)) {
        groupRow {
            Column(modifier = Modifier.weight(1f)) {
                mealCompactField(
                    value = draft.nameText,
                    onValueChange = { controller.onComponentNameChanged(draft.key, it) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .semantics { if (errorText.isNotEmpty()) error(errorText) },
                    enabled = enabled,
                    config = MealFieldConfig(
                        placeholder = stringResource(R.string.meal_component_name),
                        isError = error != null,
                        flat = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                    ),
                )
                if (source.isNotEmpty()) {
                    Text(
                        text = source,
                        style = DdiaryTypography.from(MaterialTheme.typography).meta,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = DdiaryDimensions.space2, bottom = DdiaryDimensions.space1),
                    )
                }
            }
        }
    }
    if (errorText.isNotEmpty()) {
        inlineError(errorText, DdiaryTypography.from(MaterialTheme.typography), validationColors())
    }
}

@Composable
private fun amountGroup(
    draft: MealComponentDraft,
    errors: MealComponentErrors?,
    enabled: Boolean,
    controller: MealFormController,
) {
    val formatter = rememberMealFormatter()
    val countError = errors?.count?.let { mealErrorMessage(it, formatter) }.orEmpty()
    val gramsError = errors?.grams?.let { mealErrorMessage(it, formatter) }.orEmpty()
    formGroup(caption = null) {
        countRow(draft, countError, enabled, controller)
        groupDivider()
        unitRow(draft, enabled, controller)
        if (draft.showsGrams()) {
            groupDivider()
            groupRow {
                mealGramsField(draft, gramsError, enabled, controller)
            }
        }
    }
    listOf(countError, gramsError).filter { it.isNotEmpty() }.forEach {
        inlineError(it, DdiaryTypography.from(MaterialTheme.typography), validationColors())
    }
}

@Composable
private fun validationColors(): DdiaryColors = DdiaryColors.from(MaterialTheme.colorScheme)

@Composable
private fun countRow(
    draft: MealComponentDraft,
    countError: String,
    enabled: Boolean,
    controller: MealFormController,
) {
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    val focusManager = LocalFocusManager.current
    groupRow {
        Text(
            text = stringResource(R.string.meal_count_label),
            style = typography.body,
            modifier = Modifier.weight(1f),
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            stepperButton(
                symbol = MINUS_SIGN,
                description = stringResource(R.string.meal_component_less, draft.nameText),
                enabled = enabled,
                typography = typography,
                onClick = { controller.onComponentCountDecremented(draft.key) },
            )
            mealCompactField(
                value = draft.countText,
                onValueChange = { controller.onComponentCountChanged(draft.key, it) },
                modifier = Modifier
                    .width(COUNT_FIELD_WIDTH)
                    .semantics { if (countError.isNotEmpty()) error(countError) },
                enabled = enabled,
                config = MealFieldConfig(
                    isError = countError.isNotEmpty(),
                    flat = true,
                    textAlign = TextAlign.Center,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Next),
                    keyboardActions = KeyboardActions(onNext = { focusManager.clearFocus() }),
                ),
            )
            stepperButton(
                symbol = PLUS_SIGN,
                description = stringResource(R.string.meal_component_more, draft.nameText),
                enabled = enabled,
                typography = typography,
                onClick = { controller.onComponentCountIncremented(draft.key) },
            )
        }
    }
}

@Composable
private fun unitRow(draft: MealComponentDraft, enabled: Boolean, controller: MealFormController) {
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    val unitLabel = naturalUnitLabel(draft.unit)
    val description = stringResource(R.string.meal_unit_change, draft.nameText, unitLabel)
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    groupRow(
        modifier = Modifier.semantics { contentDescription = description },
        onClick = if (enabled) ({ controller.onUnitDialogOpened(draft.key) }) else null,
    ) {
        Text(
            text = stringResource(R.string.meal_unit_label),
            style = typography.body,
            modifier = Modifier.weight(1f),
        )
        Text(text = unitLabel, style = typography.body, color = muted)
        Text(text = CHEVRON, style = typography.body, color = muted)
    }
}

@Composable
private fun componentTotalsLine(state: MealFormUiState, draft: MealComponentDraft) {
    val repeatsTheCards = !draft.per100g && draft.countValue() == 1.0 && state.portionFactor == 1.0
    if (repeatsTheCards) return
    val macros = state.componentMacros(draft.key) ?: return
    val formatter = rememberMealFormatter()
    val carbs = formatter.formatWhole(macros.carbsGrams)
    val protein = formatter.formatWhole(macros.proteinGrams)
    val fat = formatter.formatWhole(macros.fatGrams)
    val kcal = formatter.formatWhole(macros.kcal)
    Text(
        text = if (state.portionFactor == 1.0) {
            stringResource(R.string.meal_component_totals, carbs, protein, fat, kcal)
        } else {
            val factor = formatter.formatCount(state.portionFactor)
            stringResource(R.string.meal_component_totals_factor, carbs, protein, fat, kcal, factor)
        },
        style = DdiaryTypography.from(MaterialTheme.typography).meta,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.fillMaxWidth().padding(horizontal = DdiaryDimensions.space3),
    )
}

@Composable
private fun actionsGroup(
    draft: MealComponentDraft,
    inFavourites: Boolean,
    enabled: Boolean,
    controller: MealFormController,
) {
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    val removeDescription = stringResource(R.string.meal_component_remove_description, draft.nameText)
    formGroup(caption = null) {
        groupRow(onClick = if (enabled) ({ controller.onFavouriteToggled(draft.key) }) else null) {
            val labelRes = if (inFavourites) R.string.meal_favourite_remove else R.string.meal_favourite_add
            Text(text = stringResource(labelRes), style = typography.body, color = MaterialTheme.colorScheme.primary)
        }
        groupDivider()
        groupRow(
            modifier = Modifier.semantics { contentDescription = removeDescription },
            onClick = if (enabled) ({ controller.onComponentRemoved(draft.key) }) else null,
        ) {
            Text(
                text = stringResource(R.string.meal_remove_from_meal),
                style = typography.body,
                color = MaterialTheme.colorScheme.error,
            )
        }
    }
}

@Composable
internal fun stepperButton(
    symbol: String,
    description: String,
    enabled: Boolean,
    typography: DdiaryTypography,
    onClick: () -> Unit,
) {
    IconButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier
            .size(DdiaryDimensions.minTouchTarget)
            .semantics { contentDescription = description },
    ) {
        Text(text = symbol, style = typography.label)
    }
}
