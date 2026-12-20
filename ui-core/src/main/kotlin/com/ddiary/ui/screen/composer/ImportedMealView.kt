package com.ddiary.ui.screen.composer

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import com.ddiary.domain.EventTime
import com.ddiary.domain.SourceId
import com.ddiary.ui.R
import com.ddiary.ui.screen.manualglucose.saveErrorBanner
import com.ddiary.ui.theme.DdiaryDimensions
import com.ddiary.ui.theme.DdiaryTypography

/**
 * The read-only view scrolls like the forms do, so a long text keeps the chart chip reachable;
 * Delete stays pinned below it.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ColumnScope.importedMealBody(
    meal: ImportedMealUi,
    state: ComposerUiState,
    viewModel: ComposerViewModel,
    onShowOnChart: ((EventTime) -> Unit)?,
) {
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    Column(
        modifier = Modifier
            .weight(1f, fill = false)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(DdiaryDimensions.space4),
    ) {
        importedMealView(meal = meal, time = state.time)
        if (state.editingRecordId != null) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(DdiaryDimensions.space2),
                verticalArrangement = Arrangement.spacedBy(DdiaryDimensions.space2),
            ) {
                val chipsEnabled = !state.meal.isSaving && !state.isDeleting
                repeatMealChip(
                    enabled = chipsEnabled,
                    onClick = viewModel.repeatMeal::onRequested,
                    typography = typography,
                )
                if (onShowOnChart != null) {
                    showOnChartChip(
                        enabled = chipsEnabled,
                        onClick = { viewModel.onShowOnChart()?.let(onShowOnChart) },
                        typography = typography,
                    )
                }
            }
        }
    }
    saveErrorBanner(visible = state.deleteErrorVisible, messageRes = R.string.delete_error)
    importedMealFooter(state = state, onDelete = viewModel.recordActions::onDeleteRequested)
}

@Composable
internal fun importedMealView(meal: ImportedMealUi, time: TimeChipState) {
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    val formatter = MealNumberFormatter(LocalConfiguration.current.locales[0])
    val unreported = stringResource(R.string.meal_imported_unreported)
    fun grams(value: Double?): String = value?.let(formatter::formatMacro) ?: unreported
    Column(verticalArrangement = Arrangement.spacedBy(DdiaryDimensions.space2)) {
        Text(text = chipLabel(time), style = typography.label)
        if (meal.text.isNotBlank()) Text(text = meal.text, style = typography.body)
        if (meal.carbsGrams == null) {
            Text(text = stringResource(R.string.meal_imported_carbs_not_set), style = typography.body)
        }
        if (meal.carbsGrams != null || meal.proteinGrams != null || meal.fatGrams != null) {
            Text(
                text = stringResource(
                    R.string.meal_imported_macros,
                    grams(meal.carbsGrams),
                    grams(meal.proteinGrams),
                    grams(meal.fatGrams),
                ),
                style = typography.body,
            )
        }
        sourceName(meal.source)?.let { name ->
            Text(text = stringResource(R.string.meal_imported_source, name), style = typography.meta)
        }
    }
}

/** Only the companion has a label, as in History; other source ids are not shown as copy. */
@Composable
private fun sourceName(source: SourceId): String? = when (source) {
    SourceId.LOCAL_COMPANION -> stringResource(R.string.history_source_companion)
    else -> null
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
