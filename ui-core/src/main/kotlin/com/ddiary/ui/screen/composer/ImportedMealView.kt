package com.ddiary.ui.screen.composer

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import com.ddiary.domain.SourceId
import com.ddiary.ui.R
import com.ddiary.ui.theme.DdiaryDimensions
import com.ddiary.ui.theme.DdiaryTypography

@Composable
internal fun importedMealView(meal: ImportedMealUi, time: TimeChipState) {
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    val formatter = MealNumberFormatter(LocalConfiguration.current.locales[0])
    val unreported = stringResource(R.string.meal_imported_unreported)
    fun grams(value: Double?): String = value?.let(formatter::formatMacro) ?: unreported
    Column(verticalArrangement = Arrangement.spacedBy(DdiaryDimensions.space2)) {
        Text(text = chipLabel(time), style = typography.label)
        if (meal.text.isNotBlank()) Text(text = meal.text, style = typography.body)
        Text(
            text = if (meal.carbsGrams == null) {
                stringResource(R.string.meal_imported_carbs_not_set)
            } else {
                stringResource(
                    R.string.meal_imported_macros,
                    grams(meal.carbsGrams),
                    grams(meal.proteinGrams),
                    grams(meal.fatGrams),
                )
            },
            style = typography.body,
        )
        Text(
            text = stringResource(R.string.meal_imported_source, sourceName(meal.source)),
            style = typography.meta,
        )
    }
}

@Composable
private fun sourceName(source: SourceId): String = when (source) {
    SourceId.LOCAL_COMPANION -> stringResource(R.string.history_source_companion)
    else -> source.value
}

@Composable
internal fun importedMealFooter(state: ComposerUiState, onDelete: () -> Unit) {
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    TextButton(
        onClick = onDelete,
        enabled = !state.isDeleting,
        modifier = Modifier.heightIn(min = DdiaryDimensions.minTouchTarget),
    ) {
        Text(text = stringResource(R.string.composer_delete), style = typography.label)
    }
}
