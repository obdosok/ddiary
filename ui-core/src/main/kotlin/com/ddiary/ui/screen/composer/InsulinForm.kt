package com.ddiary.ui.screen.composer

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import com.ddiary.ui.theme.DdiaryDimensions

/** Insulin form of the composer sheet (docs/specs/ui/0002-manual-insulin-logging.md section 2). */
@Composable
internal fun insulinForm(
    state: InsulinFormUiState,
    controller: InsulinFormController,
    isEditing: Boolean = false,
) {
    Column(verticalArrangement = Arrangement.spacedBy(DdiaryDimensions.space4)) {
        insulinDoseAndTypeSection(
            state = state,
            onDoseChange = controller::onDoseChanged,
            onCategorySelected = controller::onCategorySelected,
            onInsulinClicked = { controller.onPickerVisibilityChanged(true) },
            categoryEnabled = !isEditing,
        )
        injectionSiteSection(
            state = state,
            onSiteSelected = controller::onSiteSelected,
            onSideClicked = controller::onSideClicked,
        )
        if (isEditing) {
            airShotRow(
                isAirShot = state.isAirShot,
                enabled = !state.isSaving,
                onAirShotChanged = controller.onAirShotChanged,
            )
        }
    }
}
