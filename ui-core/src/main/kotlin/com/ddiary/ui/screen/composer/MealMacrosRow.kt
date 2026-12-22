package com.ddiary.ui.screen.composer

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.ddiary.ui.R
import com.ddiary.ui.theme.DdiaryColors
import com.ddiary.ui.theme.DdiaryDimensions
import com.ddiary.ui.theme.DdiaryTypography

private const val STACKED_MACROS_FONT_SCALE = 1.5f
private const val EMPTY_VALUE = "\u2014"
private val MACRO_FIELD_HEIGHT = 48.dp

/**
 * NUTRITION: the basis segmented control "per 1 slice | per 100 g" and the three macro values as large numbers in
 * one group, shown and typed in the chosen basis (UI spec 0003 section 2a).
 */
@Composable
internal fun mealNutritionSection(
    draft: MealComponentDraft,
    errors: MealComponentErrors?,
    enabled: Boolean,
    controller: MealFormController,
) {
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    val colors = DdiaryColors.from(MaterialTheme.colorScheme)
    val formatter = rememberMealFormatter()
    val available = draft.gramsLimit() != null
    val fields = macroFields(draft, errors, controller)
    val basisLabels = listOf(naturalUnitLabel(draft.unit), stringResource(R.string.meal_basis_100g))
    Column(verticalArrangement = Arrangement.spacedBy(DdiaryDimensions.space1)) {
        formCaption(stringResource(R.string.meal_nutrition_caption))
        segmentedControl(
            labels = basisLabels,
            selectedIndex = if (draft.per100g) 1 else 0,
            onSelected = { controller.onComponentBasisChanged(draft.key, it == 1) },
            modifier = Modifier.fillMaxWidth(),
            isEnabled = { enabled && (it == 0 || available) },
        )
    }
    formGroup(caption = null) {
        if (LocalDensity.current.fontScale >= STACKED_MACROS_FONT_SCALE) {
            fields.forEachIndexed { index, field ->
                if (index > 0) groupDivider()
                groupRow {
                    mealSectionLabel(stringResource(field.labelRes), modifier = Modifier.weight(1f))
                    macroValueField(Modifier.weight(1f), field, enabled)
                }
            }
        } else {
            Row(modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
                fields.forEachIndexed { index, field ->
                    if (index > 0) VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Column(
                        modifier = Modifier.weight(1f).padding(vertical = DdiaryDimensions.space2),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        macroValueField(Modifier.fillMaxWidth(), field, enabled)
                        mealSectionLabel(stringResource(field.labelRes))
                    }
                }
            }
        }
    }
    mealSugarsGroup(draft, errors?.sugars, enabled, controller)
    if (!available) {
        Text(
            text = stringResource(R.string.meal_basis_needs_grams),
            style = typography.meta,
            modifier = Modifier.padding(horizontal = DdiaryDimensions.space3),
        )
    }
    fields.forEach { field ->
        field.error?.let { inlineError(mealErrorMessage(it, formatter), typography, colors) }
    }
    errors?.sugars?.let { inlineError(mealErrorMessage(it, formatter), typography, colors) }
    errors?.overWeight?.let { inlineError(mealErrorMessage(it, formatter), typography, colors) }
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
) {
    val labelRes: Int get() = kind.labelRes
}

private enum class MacroKind(val labelRes: Int) {
    CARBS(R.string.meal_carbs),
    PROTEIN(R.string.meal_protein),
    FAT(R.string.meal_fat),
}

@Composable
private fun macroValueField(modifier: Modifier, field: MacroFieldData, enabled: Boolean) {
    val colors = DdiaryColors.from(MaterialTheme.colorScheme)
    val formatter = rememberMealFormatter()
    val focusManager = LocalFocusManager.current
    val label = stringResource(field.labelRes)
    val errorText = field.error?.let { mealErrorMessage(it, formatter) }.orEmpty()
    val color = if (field.error != null) colors.validationError else MaterialTheme.colorScheme.onSurface
    BasicTextField(
        value = field.value,
        onValueChange = field.onChange,
        modifier = modifier
            .heightIn(min = MACRO_FIELD_HEIGHT)
            .semantics {
                contentDescription = label
                if (errorText.isNotEmpty()) error(errorText)
            },
        enabled = enabled,
        singleLine = true,
        textStyle = MaterialTheme.typography.headlineSmall.copy(color = color, textAlign = TextAlign.Center),
        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
        decorationBox = { inner ->
            Box(
                modifier = Modifier.fillMaxWidth().heightIn(min = MACRO_FIELD_HEIGHT),
                contentAlignment = Alignment.Center,
            ) {
                if (field.value.isEmpty()) {
                    Text(
                        text = EMPTY_VALUE,
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                inner()
            }
        },
    )
}
