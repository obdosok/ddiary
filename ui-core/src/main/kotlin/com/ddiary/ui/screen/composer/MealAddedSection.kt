package com.ddiary.ui.screen.composer

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import com.ddiary.ui.R
import com.ddiary.ui.theme.DdiaryDimensions
import com.ddiary.ui.theme.DdiaryTypography

/** The "Added" group: the name, the photos, the component rows and, last, "Add more" (UI spec 0003 section 2a). */
@Composable
internal fun addedSection(
    state: MealFormUiState,
    controller: MealFormController,
    enabled: Boolean,
    launcher: MealPhotoLauncher?,
) {
    val refineVersion = state.ai.current?.takeIf { state.hasAiComponent }
    val draftVersion = refineVersion?.takeUnless { it.isSavedRows }
    val caption = if (draftVersion != null) R.string.ai_added_draft else R.string.meal_added_label
    formGroup(caption = stringResource(caption)) {
        mealNameRow(state, controller, enabled)
        groupDivider()
        if (state.photos.isNotEmpty()) mealPhotoRows(state, controller, launcher)
        // A title-only editor parses its title from the field's results instead.
        if (state.components.isEmpty() && state.photos.isNotEmpty()) {
            aiParsePhotoRow(state, enabled, controller)
            groupDivider()
        }
        if (draftVersion != null) aiDraftHead(state.description, draftVersion)
        state.components.forEach { draft ->
            val key = draft.key
            val macros = state.componentMacros(key)
            aiChangedRow(key in state.ai.changedKeys) {
                mealComponentRow(
                    draft = draft,
                    errors = state.errors[key],
                    totals = MealRowTotals(
                        carbsGrams = state.componentCarbs(key),
                        sugarsGrams = state.componentSugars(key),
                        proteinGrams = macros?.proteinGrams,
                        fatGrams = macros?.fatGrams,
                    ),
                    enabled = enabled,
                    actions = MealRowActions(
                        onOpen = { controller.onComponentExpanded(key) },
                        onRemove = { controller.onComponentRemoved(key) },
                    ),
                )
            }
            groupDivider()
        }
        if (refineVersion != null) {
            aiRefineLine(state.ai, controller, enabled, state.photos.isNotEmpty())
            groupDivider()
        }
        // The title-only editor keeps its pre-filled field in place of this row (D186).
        if (!state.isTitleOnlyEditor()) addMoreRow(state, controller, launcher, enabled)
    }
}

@Composable
private fun addMoreRow(
    state: MealFormUiState,
    controller: MealFormController,
    launcher: MealPhotoLauncher?,
    enabled: Boolean,
) {
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    val colour = MaterialTheme.colorScheme.primary
    groupRow {
        Row(
            modifier = Modifier
                .weight(1f)
                .heightIn(min = DdiaryDimensions.minTouchTarget)
                .clickable(enabled = enabled, role = Role.Button) { controller.onSearchFocusChanged(true) },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(DdiaryDimensions.space2),
        ) {
            Icon(painter = painterResource(R.drawable.ic_nav_add), contentDescription = null, tint = colour)
            Text(text = stringResource(R.string.meal_search_add_more), style = typography.label, color = colour)
        }
        mealCaptureButtons(state, controller, launcher, enabled)
    }
}
