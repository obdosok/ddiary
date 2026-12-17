package com.ddiary.ui.screen.composer

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AssistChip
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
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
import com.ddiary.ui.R
import com.ddiary.ui.theme.DdiaryColors
import com.ddiary.ui.theme.DdiaryDimensions
import com.ddiary.ui.theme.DdiaryTypography

private const val MINUS_SIGN = "\u2212"
private const val PLUS_SIGN = "+"
private const val CARET = "\u25BE"
private const val UNIT_PREFIX = "× "
private const val STACKED_MACROS_FONT_SCALE = 1.5f

/** Expanded meal component editor: name, count stepper, unit chip, macros, remove and collapse. */
@Composable
internal fun mealComponentEditor(
    draft: MealComponentDraft,
    errors: MealComponentErrors?,
    enabled: Boolean,
    controller: MealFormController,
) {
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    val colors = DdiaryColors.from(MaterialTheme.colorScheme)
    val locale = LocalConfiguration.current.locales[0]
    val formatter = remember(locale) { MealNumberFormatter(locale) }
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(DdiaryDimensions.space2),
    ) {
        componentNameField(draft, errors?.name, enabled, controller)
        countStepper(draft, errors?.count, enabled, controller)
        unitChip(
            draft = draft,
            enabled = enabled,
            typography = typography,
            onClick = { controller.onUnitDialogOpened(draft.key) },
        )
        macroFields(draft, errors, enabled, controller)
        errors?.overWeight?.let { overWeight ->
            inlineError(mealErrorMessage(overWeight, formatter), typography, colors)
        }
        editorActions(
            enabled = enabled,
            componentName = draft.nameText,
            typography = typography,
            onCollapse = controller::onComponentCollapsed,
            onRemove = { controller.onComponentRemoved(draft.key) },
        )
    }
}

@Composable
private fun componentNameField(
    draft: MealComponentDraft,
    error: MealValidationError?,
    enabled: Boolean,
    controller: MealFormController,
) {
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    val colors = DdiaryColors.from(MaterialTheme.colorScheme)
    val locale = LocalConfiguration.current.locales[0]
    val formatter = remember(locale) { MealNumberFormatter(locale) }
    val errorText = error?.let { mealErrorMessage(it, formatter) }.orEmpty()
    Column(verticalArrangement = Arrangement.spacedBy(DdiaryDimensions.space1)) {
        OutlinedTextField(
            value = draft.nameText,
            onValueChange = { controller.onComponentNameChanged(draft.key, it) },
            modifier = Modifier
                .fillMaxWidth()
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
        if (errorText.isNotEmpty()) {
            inlineError(errorText, typography, colors)
        }
    }
}

@Composable
private fun countStepper(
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
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(DdiaryDimensions.space2),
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
                    .weight(1f)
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
private fun stepperButton(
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
private fun macroFields(
    draft: MealComponentDraft,
    errors: MealComponentErrors?,
    enabled: Boolean,
    controller: MealFormController,
) {
    val stacked = LocalDensity.current.fontScale >= STACKED_MACROS_FONT_SCALE
    val fields = MacroKind.entries.map { kind ->
        when (kind) {
            MacroKind.CARBS -> MacroFieldData(kind, draft.carbsText, errors?.carbs) { text ->
                controller.onComponentCarbsChanged(draft.key, text)
            }
            MacroKind.PROTEIN -> MacroFieldData(kind, draft.proteinText, errors?.protein) { text ->
                controller.onComponentProteinChanged(draft.key, text)
            }
            MacroKind.FAT -> MacroFieldData(kind, draft.fatText, errors?.fat) { text ->
                controller.onComponentFatChanged(draft.key, text)
            }
        }
    }
    if (stacked) {
        Column(verticalArrangement = Arrangement.spacedBy(DdiaryDimensions.space2)) {
            fields.forEach { field ->
                macroField(Modifier.fillMaxWidth(), field, enabled)
            }
        }
    } else {
        Row(horizontalArrangement = Arrangement.spacedBy(DdiaryDimensions.space2)) {
            fields.forEach { field ->
                macroField(Modifier.weight(1f), field, enabled)
            }
        }
    }
}

private data class MacroFieldData(
    val kind: MacroKind,
    val value: String,
    val error: MealValidationError?,
    val onChange: (String) -> Unit,
)

private enum class MacroKind(val labelRes: Int) {
    CARBS(R.string.meal_carbs),
    PROTEIN(R.string.meal_protein),
    FAT(R.string.meal_fat),
}

@Composable
private fun macroField(modifier: Modifier, field: MacroFieldData, enabled: Boolean) {
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    val colors = DdiaryColors.from(MaterialTheme.colorScheme)
    val locale = LocalConfiguration.current.locales[0]
    val formatter = remember(locale) { MealNumberFormatter(locale) }
    val focusManager = LocalFocusManager.current
    val error = field.error
    val errorText = error?.let { mealErrorMessage(it, formatter) }.orEmpty()
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(DdiaryDimensions.space1)) {
        OutlinedTextField(
            value = field.value,
            onValueChange = field.onChange,
            modifier = Modifier
                .fillMaxWidth()
                .semantics { if (errorText.isNotEmpty()) error(errorText) },
            enabled = enabled,
            isError = error != null,
            label = { Text(text = stringResource(field.kind.labelRes)) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
        )
        if (errorText.isNotEmpty()) {
            inlineError(errorText, typography, colors)
        }
    }
}

@Composable
private fun editorActions(
    enabled: Boolean,
    componentName: String,
    typography: DdiaryTypography,
    onCollapse: () -> Unit,
    onRemove: () -> Unit,
) {
    val removeDescription = stringResource(R.string.meal_component_remove_description, componentName)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(DdiaryDimensions.space2),
    ) {
        AssistChip(
            onClick = onCollapse,
            enabled = enabled,
            modifier = Modifier.heightIn(min = DdiaryDimensions.minTouchTarget),
            label = { Text(text = stringResource(R.string.meal_collapse), style = typography.label) },
        )
        Spacer(modifier = Modifier.weight(1f))
        TextButton(
            onClick = onRemove,
            enabled = enabled,
            modifier = Modifier
                .heightIn(min = DdiaryDimensions.minTouchTarget)
                .semantics { contentDescription = removeDescription },
        ) {
            Text(text = stringResource(R.string.meal_component_remove), style = typography.label)
        }
    }
}

@Composable
private fun inlineError(text: String, typography: DdiaryTypography, colors: DdiaryColors) {
    Text(
        text = text,
        color = colors.validationError,
        style = typography.meta,
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
    )
}

@Composable
private fun mealErrorMessage(error: MealValidationError, formatter: MealNumberFormatter): String =
    when (error) {
        MealValidationError.NameRequired -> stringResource(R.string.meal_error_name)
        MealValidationError.NotANumber -> stringResource(R.string.meal_error_not_a_number)
        MealValidationError.NotPositive -> stringResource(R.string.meal_error_not_positive)
        MealValidationError.Negative -> stringResource(R.string.meal_error_negative)
        is MealValidationError.OverWeight ->
            stringResource(R.string.meal_error_over_weight, formatter.formatWhole(error.limitGrams))
    }
