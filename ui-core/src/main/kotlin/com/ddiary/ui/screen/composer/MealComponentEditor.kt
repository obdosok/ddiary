package com.ddiary.ui.screen.composer

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AssistChip
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.ddiary.ui.R
import com.ddiary.ui.theme.DdiaryColors
import com.ddiary.ui.theme.DdiaryDimensions
import com.ddiary.ui.theme.DdiaryTypography

private const val MINUS_SIGN = "\u2212"
private const val PLUS_SIGN = "+"
private const val CARET = "\u25BE"
private const val UNIT_PREFIX = "× "
private const val BADGE_SEPARATOR = " · "
private const val CROSS = "\u00D7"
private val COUNT_FIELD_WIDTH = 88.dp
private val HEADER_META_MAX_WIDTH = 96.dp

/** What the card shows about a component beside its draft: carbs and favourite state. */
internal data class MealEditorSummary(val carbsGrams: Double?, val inFavourites: Boolean)

/** Expanded meal component card: header, count and unit, macros, actions. */
@Composable
internal fun mealComponentEditor(
    draft: MealComponentDraft,
    errors: MealComponentErrors?,
    enabled: Boolean,
    controller: MealFormController,
    summary: MealEditorSummary,
) {
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    val colors = DdiaryColors.from(MaterialTheme.colorScheme)
    val locale = LocalConfiguration.current.locales[0]
    val formatter = remember(locale) { MealNumberFormatter(locale) }
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(DdiaryDimensions.space3),
            verticalArrangement = Arrangement.spacedBy(DdiaryDimensions.space2),
        ) {
            componentHeader(draft, errors?.name, summary.carbsGrams, enabled, controller)
            countAndUnit(draft, errors?.count, enabled, controller)
            if (draft.showsGrams()) {
                if (draft.hasSizes()) {
                    mealSizeRow(draft, enabled, controller)
                } else {
                    mealGramsField(draft, errors?.grams, enabled, controller)
                }
            }
            mealTextureRow(draft, enabled, controller)
            mealMacrosRow(draft, errors, enabled, controller)
            errors?.overWeight?.let { overWeight ->
                inlineError(mealErrorMessage(overWeight, formatter), typography, colors)
            }
            editorActions(draft, enabled, summary.inFavourites, controller)
        }
    }
}

@Composable
private fun componentHeader(
    draft: MealComponentDraft,
    error: MealValidationError?,
    carbsGrams: Double?,
    enabled: Boolean,
    controller: MealFormController,
) {
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    val colors = DdiaryColors.from(MaterialTheme.colorScheme)
    val locale = LocalConfiguration.current.locales[0]
    val formatter = remember(locale) { MealNumberFormatter(locale) }
    val errorText = error?.let { mealErrorMessage(it, formatter) }.orEmpty()
    val removeDescription = stringResource(R.string.meal_component_remove_description, draft.nameText)
    val badges = mealBadgeParts(draft).joinToString(BADGE_SEPARATOR)
    Column(verticalArrangement = Arrangement.spacedBy(DdiaryDimensions.space1)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(DdiaryDimensions.space2),
        ) {
            OutlinedTextField(
                value = draft.nameText,
                onValueChange = { controller.onComponentNameChanged(draft.key, it) },
                modifier = Modifier
                    .weight(1f)
                    .semantics {
                        heading()
                        if (errorText.isNotEmpty()) error(errorText)
                    },
                enabled = enabled,
                label = { Text(text = stringResource(R.string.meal_component_name)) },
                isError = error != null,
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
            )
            Column(
                modifier = Modifier.widthIn(max = HEADER_META_MAX_WIDTH),
                horizontalAlignment = Alignment.End,
            ) {
                carbsGrams?.let { carbs ->
                    Text(
                        text = stringResource(R.string.meal_component_carbs, formatter.formatWhole(carbs)),
                        style = typography.label,
                        maxLines = 1,
                    )
                }
                if (badges.isNotEmpty()) Text(text = badges, style = typography.meta)
            }
            IconButton(
                onClick = { controller.onComponentRemoved(draft.key) },
                enabled = enabled,
                modifier = Modifier
                    .size(DdiaryDimensions.minTouchTarget)
                    .semantics { contentDescription = removeDescription },
            ) {
                Text(text = CROSS, style = typography.title)
            }
        }
        if (errorText.isNotEmpty()) {
            inlineError(errorText, typography, colors)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun countAndUnit(
    draft: MealComponentDraft,
    error: MealValidationError?,
    enabled: Boolean,
    controller: MealFormController,
) {
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    val colors = DdiaryColors.from(MaterialTheme.colorScheme)
    val locale = LocalConfiguration.current.locales[0]
    val formatter = remember(locale) { MealNumberFormatter(locale) }
    val focusManager = LocalFocusManager.current
    val errorText = error?.let { mealErrorMessage(it, formatter) }.orEmpty()
    Column(verticalArrangement = Arrangement.spacedBy(DdiaryDimensions.space1)) {
        FlowRow(
            verticalArrangement = Arrangement.spacedBy(DdiaryDimensions.space1),
            horizontalArrangement = Arrangement.spacedBy(DdiaryDimensions.space2),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            stepperButton(
                symbol = MINUS_SIGN,
                description = stringResource(R.string.meal_component_less, draft.nameText),
                enabled = enabled,
                typography = typography,
                onClick = { controller.onComponentCountDecremented(draft.key) },
            )
            OutlinedTextField(
                value = draft.countText,
                onValueChange = { controller.onComponentCountChanged(draft.key, it) },
                modifier = Modifier
                    .width(COUNT_FIELD_WIDTH)
                    .semantics { if (errorText.isNotEmpty()) error(errorText) },
                enabled = enabled,
                isError = error != null,
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Next),
                keyboardActions = KeyboardActions(onNext = { focusManager.clearFocus() }),
            )
            stepperButton(
                symbol = PLUS_SIGN,
                description = stringResource(R.string.meal_component_more, draft.nameText),
                enabled = enabled,
                typography = typography,
                onClick = { controller.onComponentCountIncremented(draft.key) },
            )
            unitChip(
                draft = draft,
                enabled = enabled,
                typography = typography,
                onClick = { controller.onUnitDialogOpened(draft.key) },
            )
        }
        if (errorText.isNotEmpty()) {
            inlineError(errorText, typography, colors)
        }
    }
}

@Composable
private fun unitChip(
    draft: MealComponentDraft,
    enabled: Boolean,
    typography: DdiaryTypography,
    onClick: () -> Unit,
) {
    val unitLabel = naturalUnitLabel(draft.unit)
    val description = stringResource(R.string.meal_unit_change, draft.nameText, unitLabel)
    AssistChip(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier
            .heightIn(min = DdiaryDimensions.minTouchTarget)
            .semantics { contentDescription = description },
        label = { Text(text = UNIT_PREFIX + unitLabel, style = typography.label) },
        trailingIcon = {
            Text(text = CARET, style = typography.label, modifier = Modifier.clearAndSetSemantics {})
        },
    )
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
        Text(text = symbol, style = typography.title)
    }
}

@Composable
private fun editorActions(
    draft: MealComponentDraft,
    enabled: Boolean,
    inFavourites: Boolean,
    controller: MealFormController,
) {
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(DdiaryDimensions.space2),
    ) {
        AssistChip(
            onClick = controller::onComponentCollapsed,
            enabled = enabled,
            modifier = Modifier.heightIn(min = DdiaryDimensions.minTouchTarget),
            label = { Text(text = stringResource(R.string.meal_collapse), style = typography.label) },
        )
        AssistChip(
            onClick = { controller.onFavouriteToggled(draft.key) },
            enabled = enabled,
            modifier = Modifier.heightIn(min = DdiaryDimensions.minTouchTarget),
            label = {
                val labelRes = if (inFavourites) R.string.meal_favourite_remove else R.string.meal_favourite_add
                Text(text = stringResource(labelRes), style = typography.label)
            },
        )
    }
}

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
        is MealValidationError.OverWeight ->
            stringResource(R.string.meal_error_over_weight, formatter.formatWhole(error.limitGrams))
    }
