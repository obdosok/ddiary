package com.ddiary.ui.screen.composer

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import com.ddiary.ui.R
import com.ddiary.ui.theme.DdiaryDimensions
import com.ddiary.ui.theme.DdiaryTypography

/** What stands left of the close button in the sheet's first row. */
internal enum class ComposerHeadContent { TABS, MEAL_TOTAL, EDIT_TITLE }

/** UI spec 0013 "Compact head" and UI spec 0003 section 2a: tabs, the pinned meal total, or "Edit". */
internal fun ComposerUiState.headContent(): ComposerHeadContent {
    val editing = editingRecordId != null
    val mealForm = selectedTab == ComposerTab.MEAL && importedMeal == null
    val titleOnly = meal.openingComponents.isEmpty() && meal.components.isEmpty()
    return when {
        importedMeal != null || (editing && !mealForm) -> ComposerHeadContent.EDIT_TITLE
        !mealForm || !meal.showsAddedGroup(editing) -> ComposerHeadContent.TABS
        editing && titleOnly -> ComposerHeadContent.EDIT_TITLE
        else -> ComposerHeadContent.MEAL_TOTAL
    }
}

/** The sheet's first row; the meal total hides while the keyboard is open, the close button stays. */
@Composable
internal fun composerHead(state: ComposerUiState, viewModel: ComposerViewModel, imeVisible: Boolean) {
    Row(verticalAlignment = Alignment.Top) {
        Box(modifier = Modifier.weight(1f)) {
            when (state.headContent()) {
                ComposerHeadContent.TABS ->
                    typeTabs(selected = state.selectedTab, onSelected = viewModel::onTabSelected)
                ComposerHeadContent.MEAL_TOTAL -> if (!imeVisible) mealTotalsBar(state = state.meal)
                ComposerHeadContent.EDIT_TITLE -> editTitle()
            }
        }
        IconButton(
            onClick = { viewModel.onDismissRequested() },
            modifier = Modifier.size(DdiaryDimensions.minTouchTarget),
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_close),
                contentDescription = stringResource(R.string.common_cancel),
            )
        }
    }
}

@Composable
private fun editTitle() {
    Box(
        modifier = Modifier.heightIn(min = DdiaryDimensions.minTouchTarget),
        contentAlignment = Alignment.CenterStart,
    ) {
        Text(
            text = stringResource(R.string.composer_title_edit),
            style = DdiaryTypography.from(MaterialTheme.typography).title,
            modifier = Modifier.semantics { heading() },
        )
    }
}
