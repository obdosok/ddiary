package com.ddiary.ui.screen.composer

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import com.ddiary.domain.meal.MacroSource
import com.ddiary.domain.meal.MealTexture
import com.ddiary.ui.R
import com.ddiary.ui.theme.DdiaryColors
import com.ddiary.ui.theme.DdiaryDimensions
import com.ddiary.ui.theme.DdiaryTypography

private val SIZE_CHOICES = listOf(
    MealChoice(MealSize.SMALL, R.string.meal_size_small),
    MealChoice(MealSize.MEDIUM, R.string.meal_size_medium),
    MealChoice(MealSize.LARGE, R.string.meal_size_large),
)

private val TEXTURE_CHOICES = listOf(
    MealChoice(MealTexture.LIQUID, R.string.meal_texture_liquid),
    MealChoice(MealTexture.SOFT, R.string.meal_texture_soft),
    MealChoice(MealTexture.SOLID, R.string.meal_texture_solid),
)

private const val BADGE_SEPARATOR = " · "

/** A labelled row of single-choice chips; the selected chip announces its state. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun <T> mealChoiceRow(
    labelRes: Int,
    choices: List<MealChoice<T>>,
    selected: T?,
    enabled: Boolean,
    onSelected: (T) -> Unit,
) {
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    Column(verticalArrangement = Arrangement.spacedBy(DdiaryDimensions.space1)) {
        Text(text = stringResource(labelRes), style = typography.label)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(DdiaryDimensions.space2),
            verticalArrangement = Arrangement.spacedBy(DdiaryDimensions.space2),
        ) {
            choices.forEach { choice ->
                FilterChip(
                    selected = selected == choice.value,
                    onClick = { onSelected(choice.value) },
                    enabled = enabled,
                    modifier = Modifier.heightIn(min = DdiaryDimensions.minTouchTarget),
                    label = { Text(text = stringResource(choice.labelRes), style = typography.label) },
                )
            }
        }
    }
}

@Composable
internal fun mealGramsField(
    draft: MealComponentDraft,
    error: MealValidationError?,
    enabled: Boolean,
    controller: MealFormController,
) {
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    val locale = LocalConfiguration.current.locales[0]
    val formatter = remember(locale) { MealNumberFormatter(locale) }
    val errorText = error?.let { mealErrorMessage(it, formatter) }.orEmpty()
    Column(verticalArrangement = Arrangement.spacedBy(DdiaryDimensions.space1)) {
        OutlinedTextField(
            value = draft.gramsText,
            onValueChange = { controller.onComponentGramsChanged(draft.key, it) },
            modifier = Modifier
                .fillMaxWidth()
                .semantics { if (errorText.isNotEmpty()) error(errorText) },
            enabled = enabled,
            isError = error != null,
            singleLine = true,
            label = { Text(text = stringResource(R.string.meal_grams_per_unit, naturalUnitLabel(draft.unit))) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Next),
        )
        if (errorText.isNotEmpty()) {
            inlineError(errorText, typography, DdiaryColors.from(MaterialTheme.colorScheme))
        }
    }
}

@Composable
internal fun mealSizeRow(draft: MealComponentDraft, enabled: Boolean, controller: MealFormController) {
    mealChoiceRow(
        labelRes = R.string.meal_size_label,
        choices = SIZE_CHOICES.filter { draft.sizeGrams(it.value) != null },
        selected = MealSize.entries.firstOrNull { size ->
            draft.sizeGrams(size)?.let { it == draft.gramsPerUnit } == true
        },
        enabled = enabled,
        onSelected = { controller.onComponentSizeSelected(draft.key, it) },
    )
}

@Composable
internal fun mealTextureRow(draft: MealComponentDraft, enabled: Boolean, controller: MealFormController) {
    mealChoiceRow(
        labelRes = R.string.meal_texture_label,
        choices = TEXTURE_CHOICES,
        selected = draft.texture,
        enabled = enabled,
        onSelected = { controller.onComponentTextureSelected(draft.key, it) },
    )
}

/** Read-only text badges: where the macros came from and whether the component is a dish. */
@Composable
internal fun mealBadges(draft: MealComponentDraft) {
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    val text = mealBadgeParts(draft).joinToString(BADGE_SEPARATOR)
    if (text.isNotEmpty()) Text(text = text, style = typography.meta)
}

@Composable
internal fun mealBadgeParts(draft: MealComponentDraft): List<String> = listOfNotNull(
    mealSourceRes(draft.macroSource)?.let { stringResource(it) },
    if (draft.isDish) stringResource(R.string.meal_dish) else null,
)

private fun mealSourceRes(source: MacroSource): Int? = when (source) {
    MacroSource.MANUAL -> R.string.meal_source_manual
    MacroSource.HISTORY -> R.string.meal_source_history
    MacroSource.LIBRARY -> R.string.meal_source_library
    MacroSource.BARCODE, MacroSource.LLM -> null
}

@Composable
internal fun mealTextureLabel(texture: MealTexture): String =
    stringResource(TEXTURE_CHOICES.first { it.value == texture }.labelRes)
