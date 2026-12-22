package com.ddiary.ui.screen.composer

import com.ddiary.domain.EventTime

/** Immutable composer sheet state (docs/specs/ui/0013-home-and-app-shell.md). */
data class ComposerUiState(
    val isOpen: Boolean,
    val editingRecordId: String?,
    val selectedTab: ComposerTab,
    val time: TimeChipState,
    val glucose: GlucoseFormUiState,
    val insulin: InsulinFormUiState,
    val meal: MealFormUiState = MealFormUiState(),
    val activity: ActivityFormUiState = ActivityFormUiState(),
    val discardDialogVisible: Boolean,
    val deletePrompt: DeleteRecordPrompt? = null,
    val deleteErrorVisible: Boolean = false,
    val isDeleting: Boolean = false,
    val pendingShowOnChart: EventTime? = null,
    val importedMeal: ImportedMealUi? = null,
    val pendingRepeat: Boolean = false,
)

internal fun ComposerUiState.closed(): ComposerUiState = copy(
    isOpen = false,
    editingRecordId = null,
    discardDialogVisible = false,
    deletePrompt = null,
    deleteErrorVisible = false,
    isDeleting = false,
    pendingShowOnChart = null,
    importedMeal = null,
    pendingRepeat = false,
)

/** The inline meal search shows results while its field is focused or has text on the Meal tab. */
internal fun ComposerUiState.searchActive(): Boolean =
    selectedTab == ComposerTab.MEAL && importedMeal == null && meal.search.active

/** The search screen hides everything but the title row, the field and the results (T10.86). */
internal fun ComposerUiState.searchScreen(): Boolean =
    selectedTab == ComposerTab.MEAL && importedMeal == null && meal.searchScreen()
