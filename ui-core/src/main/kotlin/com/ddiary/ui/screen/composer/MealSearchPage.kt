package com.ddiary.ui.screen.composer

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.TextButton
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
import com.ddiary.ui.R
import com.ddiary.ui.theme.DdiaryDimensions
import com.ddiary.ui.theme.DdiaryTypography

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

/** The one entry of the form: a row-button that opens the search page (UI spec 0003 section 2a). */
@Composable
internal fun mealSearchEntry(controller: MealFormController, enabled: Boolean) {
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    groupRow(onClick = if (enabled) controller::onSearchOpened else null) {
        searchGlyph(modifier = Modifier.clearAndSetSemantics {})
        Text(
            text = stringResource(R.string.meal_search_entry),
            style = typography.body,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(start = DdiaryDimensions.space2),
        )
    }
}

/** The search page: a focused field with Cancel on top, the results below (they sit above the keyboard). */
@Composable
internal fun ColumnScope.mealSearchPage(state: MealFormUiState, controller: MealFormController, enabled: Boolean) {
    val search = state.search
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    val clear = stringResource(R.string.meal_search_clear)
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    Row(verticalAlignment = Alignment.CenterVertically) {
        searchGlyph(modifier = Modifier.clearAndSetSemantics {})
        mealCompactField(
            value = search.query,
            onValueChange = controller::onSearchChanged,
            modifier = Modifier.weight(1f).focusRequester(focus),
            enabled = enabled,
            config = MealFieldConfig(placeholder = stringResource(R.string.meal_search_entry), flat = true),
        )
        if (search.query.isNotEmpty()) {
            clearQueryButton(clear = clear, enabled = enabled, onClick = { controller.onSearchChanged("") })
        }
        TextButton(onClick = controller::onSearchClosed) {
            Text(text = stringResource(R.string.common_cancel), style = typography.label)
        }
    }
    Column(modifier = Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
        mealSearchResults(search, controller, enabled)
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
