package com.ddiary.ui.screen.composer

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.ddiary.domain.meal.MacroSource
import com.ddiary.domain.meal.MealComponent
import com.ddiary.ui.R
import com.ddiary.ui.theme.DdiaryColors
import com.ddiary.ui.theme.DdiaryDimensions
import com.ddiary.ui.theme.DdiaryTypography
import java.util.Locale

private val SEARCH_GLYPH_SIZE = 18.dp
private val CLEAR_CIRCLE_SIZE = 28.dp
private val CLEAR_GLYPH_SIZE = 12.dp
private val GLYPH_STROKE = 2.dp
private const val CLEAR_TINT_ALPHA = 0.12f
private const val DIAGONAL = 0.7071f
private const val SEARCH_CENTRE = 0.42f
private const val SEARCH_RADIUS = 0.3f
private const val SEARCH_HANDLE_END = 0.88f
private const val CROSS_INSET = 0.2f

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
            searchGlyph(modifier = Modifier.clearAndSetSemantics {})
            mealCompactField(
                value = search.query,
                onValueChange = controller::onComponentSearchChanged,
                modifier = Modifier.weight(1f).focusRequester(focus),
                enabled = enabled,
                config = MealFieldConfig(
                    placeholder = stringResource(R.string.meal_component_search_hint),
                    flat = true,
                ),
            )
            if (search.query.isNotEmpty()) {
                clearQueryButton(
                    clear = clear,
                    enabled = enabled,
                    onClick = { controller.onComponentSearchChanged("") },
                )
            }
        }
    }
}

/** Decorative magnifier (circle and handle) in the secondary content colour; carries no semantics. */
@Composable
private fun searchGlyph(modifier: Modifier = Modifier) {
    val color = MaterialTheme.colorScheme.onSurfaceVariant
    Canvas(modifier = modifier.size(SEARCH_GLYPH_SIZE)) {
        val stroke = GLYPH_STROKE.toPx()
        val radius = size.minDimension * SEARCH_RADIUS
        val centre = Offset(size.minDimension * SEARCH_CENTRE, size.minDimension * SEARCH_CENTRE)
        drawCircle(color = color, radius = radius, center = centre, style = Stroke(width = stroke))
        drawLine(
            color = color,
            start = centre + Offset(radius * DIAGONAL, radius * DIAGONAL),
            end = Offset(size.minDimension * SEARCH_HANDLE_END, size.minDimension * SEARCH_HANDLE_END),
            strokeWidth = stroke,
            cap = StrokeCap.Round,
        )
    }
}

/** A 48 dp touch target around a tinted disc with a drawn cross; the content description names the action. */
@Composable
private fun clearQueryButton(clear: String, enabled: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(DdiaryDimensions.minTouchTarget)
            .semantics { contentDescription = clear }
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(CLEAR_CIRCLE_SIZE)
                .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = CLEAR_TINT_ALPHA), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            crossGlyph(extent = CLEAR_GLYPH_SIZE, color = MaterialTheme.colorScheme.onSurface)
        }
    }
}

@Composable
private fun crossGlyph(extent: Dp, color: Color) {
    Canvas(modifier = Modifier.size(extent)) {
        val stroke = GLYPH_STROKE.toPx()
        val inset = size.minDimension * CROSS_INSET
        val far = size.minDimension - inset
        drawLine(
            color = color,
            start = Offset(inset, inset),
            end = Offset(far, far),
            strokeWidth = stroke,
            cap = StrokeCap.Round,
        )
        drawLine(
            color = color,
            start = Offset(far, inset),
            end = Offset(inset, far),
            strokeWidth = stroke,
            cap = StrokeCap.Round,
        )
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
