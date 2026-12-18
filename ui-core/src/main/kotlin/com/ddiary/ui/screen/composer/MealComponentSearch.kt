package com.ddiary.ui.screen.composer

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import com.ddiary.ui.R
import com.ddiary.ui.theme.DdiaryColors
import com.ddiary.ui.theme.DdiaryTypography

/** The last row of the Components group: "+ Component"; opened, it shows the search field and its results. */
@Composable
internal fun addComponentSection(state: MealFormUiState, controller: MealFormController, enabled: Boolean) {
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    val colors = DdiaryColors.from(MaterialTheme.colorScheme)
    val search = state.componentSearch
    if (search.open) {
        componentSearchBody(search, controller, enabled)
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
private fun componentSearchBody(search: ComponentSearchState, controller: MealFormController, enabled: Boolean) {
    val formatter = rememberMealFormatter()
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    val shown = search.query.trim() == search.resultsQuery
    Column(modifier = revealWhileFocused(Triple(search.query, search.results, shown))) {
        mealCompactField(
            value = search.query,
            onValueChange = controller::onComponentSearchChanged,
            modifier = Modifier.fillMaxWidth().focusRequester(focus),
            enabled = enabled,
            config = MealFieldConfig(label = stringResource(R.string.meal_component_search_hint)),
        )
        if (shown) {
            search.results.forEach { component ->
                componentSuggestionRow(component, formatter, enabled) { controller.onComponentSearchPicked(component) }
            }
        }
        if (search.query.isNotBlank()) {
            suggestionRow(
                title = stringResource(R.string.meal_component_new, search.query.trim()),
                subtitle = null,
                enabled = enabled,
                onClick = controller::onComponentSearchNewPicked,
            )
        }
    }
}
