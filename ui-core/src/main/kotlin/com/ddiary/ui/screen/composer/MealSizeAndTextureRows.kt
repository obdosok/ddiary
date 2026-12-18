package com.ddiary.ui.screen.composer

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.semantics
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

private val GRAMS_FIELD_WIDTH = 72.dp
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
    Column(verticalArrangement = Arrangement.spacedBy(DdiaryDimensions.space1)) {
        mealSectionLabel(stringResource(labelRes))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(DdiaryDimensions.space2),
            verticalArrangement = Arrangement.spacedBy(DdiaryDimensions.space1),
        ) {
            choices.forEach { choice ->
                FilterChip(
                    selected = selected == choice.value,
                    onClick = { onSelected(choice.value) },
                    enabled = enabled,
                    label = { mealChipText(stringResource(choice.labelRes)) },
                )
            }
        }
    }
}

/** Single-choice chips that share one line equally, in the small text style (fits four chips at 360 dp). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun <T> mealCompactChoiceRow(
    labelRes: Int,
    choices: List<MealChoice<T>>,
    selected: T?,
    enabled: Boolean,
    onSelected: (T) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(DdiaryDimensions.space1)) {
        mealSectionLabel(stringResource(labelRes))
        Row(horizontalArrangement = Arrangement.spacedBy(DdiaryDimensions.space1)) {
            choices.forEach { choice ->
                FilterChip(
                    selected = selected == choice.value,
                    onClick = { onSelected(choice.value) },
                    enabled = enabled,
                    modifier = Modifier.weight(1f),
                    label = {
                        mealChipText(stringResource(choice.labelRes))
                    },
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
    val label = stringResource(R.string.meal_grams_per_unit, naturalUnitLabel(draft.unit))
    Column(verticalArrangement = Arrangement.spacedBy(DdiaryDimensions.space1)) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(DdiaryDimensions.space2),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            mealSectionLabel(label)
            mealCompactNumberField(
                value = draft.gramsText,
                onValueChange = { controller.onComponentGramsChanged(draft.key, it) },
                enabled = enabled,
                isError = error != null,
                modifier = Modifier
                    .width(GRAMS_FIELD_WIDTH)
                    .semantics {
                        contentDescription = label
                        if (errorText.isNotEmpty()) error(errorText)
                    },
            )
            mealSectionLabel(stringResource(R.string.meal_unit_g))
        }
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

/** TEXTURE: liquid / soft / solid as a segmented control; a second tap on the selected one clears it. */
@Composable
internal fun mealTextureRow(draft: MealComponentDraft, enabled: Boolean, controller: MealFormController) {
    formGroup(caption = stringResource(R.string.meal_texture_caption)) {
        groupRow {
            segmentedControl(
                labels = TEXTURE_CHOICES.map { stringResource(it.labelRes) },
                selectedIndex = TEXTURE_CHOICES.indexOfFirst { it.value == draft.texture }.takeIf { it >= 0 },
                onSelected = { controller.onComponentTextureSelected(draft.key, TEXTURE_CHOICES[it].value) },
                modifier = Modifier.fillMaxWidth(),
                isEnabled = { enabled },
            )
        }
    }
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
