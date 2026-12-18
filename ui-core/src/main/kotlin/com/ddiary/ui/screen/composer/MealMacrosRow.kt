package com.ddiary.ui.screen.composer

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AssistChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import com.ddiary.ui.R
import com.ddiary.ui.theme.DdiaryColors
import com.ddiary.ui.theme.DdiaryDimensions
import com.ddiary.ui.theme.DdiaryTypography

private const val STACKED_MACROS_FONT_SCALE = 1.5f
private const val SWAP_ARROWS = " \u21C4"

/** Basis chip and the three labelled macro fields, shown and typed in the chosen basis (UI spec 0003 section 2). */
@Composable
internal fun mealMacrosRow(
    draft: MealComponentDraft,
    errors: MealComponentErrors?,
    enabled: Boolean,
    controller: MealFormController,
) {
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    val colors = DdiaryColors.from(MaterialTheme.colorScheme)
    val locale = LocalConfiguration.current.locales[0]
    val formatter = remember(locale) { MealNumberFormatter(locale) }
    val available = draft.gramsLimit() != null
    val stacked = LocalDensity.current.fontScale >= STACKED_MACROS_FONT_SCALE
    val fields = macroFields(draft, errors, controller)
    Column(verticalArrangement = Arrangement.spacedBy(DdiaryDimensions.space1)) {
        val chip: @Composable () -> Unit = { basisChip(draft, enabled && available, typography, controller) }
        if (stacked) {
            chip()
            fields.forEach { macroField(Modifier.fillMaxWidth(), it, enabled) }
        } else {
            Row(
                horizontalArrangement = Arrangement.spacedBy(DdiaryDimensions.space2),
                verticalAlignment = Alignment.Bottom,
            ) {
                chip()
                fields.forEach { macroField(Modifier.weight(1f), it, enabled) }
            }
        }
        if (!available) {
            Text(text = stringResource(R.string.meal_basis_needs_grams), style = typography.meta)
        }
        fields.forEach { field ->
            field.error?.let { inlineError(mealErrorMessage(it, formatter), typography, colors) }
        }
    }
}

@Composable
private fun basisChip(
    draft: MealComponentDraft,
    enabled: Boolean,
    typography: DdiaryTypography,
    controller: MealFormController,
) {
    val basisLabel = if (draft.per100g) {
        stringResource(R.string.meal_basis_100g)
    } else {
        stringResource(R.string.meal_basis_unit, naturalUnitLabel(draft.unit))
    }
    AssistChip(
        onClick = { controller.onComponentBasisChanged(draft.key, !draft.per100g) },
        enabled = enabled,
        modifier = Modifier.heightIn(min = DdiaryDimensions.minTouchTarget),
        label = { Text(text = basisLabel + SWAP_ARROWS, style = typography.label) },
    )
}

private fun macroFields(
    draft: MealComponentDraft,
    errors: MealComponentErrors?,
    controller: MealFormController,
): List<MacroFieldData> = MacroKind.entries.map { kind ->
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
    val locale = LocalConfiguration.current.locales[0]
    val formatter = remember(locale) { MealNumberFormatter(locale) }
    val focusManager = LocalFocusManager.current
    val label = stringResource(field.kind.labelRes)
    val errorText = field.error?.let { mealErrorMessage(it, formatter) }.orEmpty()
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(DdiaryDimensions.space1)) {
        Text(
            text = label,
            style = typography.meta,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        OutlinedTextField(
            value = field.value,
            onValueChange = field.onChange,
            modifier = Modifier
                .fillMaxWidth()
                .semantics {
                    contentDescription = label
                    if (errorText.isNotEmpty()) error(errorText)
                },
            enabled = enabled,
            isError = field.error != null,
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
        )
    }
}
