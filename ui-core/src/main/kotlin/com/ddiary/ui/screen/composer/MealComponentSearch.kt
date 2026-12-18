package com.ddiary.ui.screen.composer

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.ddiary.domain.meal.MacroSource
import com.ddiary.domain.meal.MealComponent
import com.ddiary.ui.R
import com.ddiary.ui.theme.DdiaryColors
import com.ddiary.ui.theme.DdiaryDimensions
import com.ddiary.ui.theme.DdiaryTypography
import java.util.Locale

private const val SEARCH_ICON = "🔍"
private const val CLEAR_ICON = "✕"

/** The last row of the Components group: "+ Component"; opened, it becomes the search field (UI spec 0003 2a). */
@Composable
internal fun addComponentSection(state: MealFormUiState, controller: MealFormController, enabled: Boolean) {
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    val colors = DdiaryColors.from(MaterialTheme.colorScheme)
    val search = state.componentSearch
    if (search.open) {
        componentSearchField(search, controller, enabled)
    } else {
        groupRow(onClick = if (enabled) controller::onComponentSearchOpened else null) {
            Column {
                Text(
                    text = stringResource(R.string.meal_add_component),
                    style = typography.body,
                    color = MaterialTheme.colorScheme.primary,
                )
                Text(
                    text = stringResource(R.string.meal_add_component_hint),
                    style = typography.meta,
                    color = colors.glucoseUnit,
                )
            }
        }
    }
}

@Composable
private fun componentSearchField(search: ComponentSearchState, controller: MealFormController, enabled: Boolean) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    val clear = stringResource(R.string.meal_search_clear)
    Column(
        modifier = revealWhileFocused(search.query).padding(top = DdiaryDimensions.space1),
    ) {
        mealSectionLabel(
            text = stringResource(R.string.meal_component_caption).uppercase(Locale.getDefault()),
            modifier = Modifier.padding(horizontal = DdiaryDimensions.space3),
        )
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = DdiaryDimensions.space2),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(text = SEARCH_ICON, modifier = Modifier.clearAndSetSemantics {})
            mealCompactField(
                value = search.query,
                onValueChange = controller::onComponentSearchChanged,
                modifier = Modifier.weight(1f).focusRequester(focus),
                enabled = enabled,
                config = MealFieldConfig(label = stringResource(R.string.meal_component_search_hint), flat = true),
            )
            if (search.query.isNotEmpty()) {
                TextButton(
                    onClick = { controller.onComponentSearchChanged("") },
                    enabled = enabled,
                    modifier = Modifier.heightIn(min = DdiaryDimensions.minTouchTarget)
                        .semantics { contentDescription = clear },
                ) { Text(text = CLEAR_ICON, modifier = Modifier.clearAndSetSemantics {}) }
            }
        }
    }
}

/** The results under the open search field: one group with history and library sections, then "New component". */
@Composable
internal fun componentSearchResults(search: ComponentSearchState, controller: MealFormController, enabled: Boolean) {
    if (!search.open) return
    val text = search.query.trim()
    val shown = text == search.resultsQuery
    val (library, history) = if (shown) {
        search.results.partition { it.macroSource == MacroSource.LIBRARY }
    } else {
        emptyList<MealComponent>() to emptyList<MealComponent>()
    }
    if (text.isEmpty() && library.isEmpty() && history.isEmpty()) return
    val match = ResultMatch(rememberMealFormatter(), highlight = text, showSource = false)
    formGroup(caption = null, modifier = revealWhileFocused(Triple(text, search.results, shown))) {
        resultSection(R.string.meal_search_history_caption, history, match, enabled, controller)
        if (history.isNotEmpty() && library.isNotEmpty()) groupDivider()
        resultSection(R.string.meal_search_library_caption, library, match, enabled, controller)
        if (text.isNotEmpty()) {
            if (history.isNotEmpty() || library.isNotEmpty()) groupDivider()
            suggestionRow(
                content = SuggestionRowContent(
                    title = stringResource(R.string.meal_component_new, text),
                    subtitle = null,
                ),
                enabled = enabled,
                onClick = controller::onComponentSearchNewPicked,
            )
        }
    }
}

@Composable
private fun resultSection(
    captionRes: Int,
    components: List<MealComponent>,
    match: ResultMatch,
    enabled: Boolean,
    controller: MealFormController,
) {
    if (components.isEmpty()) return
    mealSectionLabel(
        text = stringResource(captionRes).uppercase(Locale.getDefault()),
        modifier = Modifier.padding(horizontal = DdiaryDimensions.space3, vertical = DdiaryDimensions.space1),
        isHeading = true,
    )
    components.forEachIndexed { index, component ->
        if (index > 0) groupDivider()
        componentSuggestionRow(component, match, enabled) {
            controller.onComponentSearchPicked(component)
        }
    }
}
