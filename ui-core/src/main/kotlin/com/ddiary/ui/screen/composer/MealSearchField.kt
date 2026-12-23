package com.ddiary.ui.screen.composer

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.ddiary.ui.R
import com.ddiary.ui.theme.DdiaryDimensions

private val FIELD_CORNER = 24.dp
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

/**
 * The one entry of the form: a rounded single-line search field at its top (UI spec 0003 section 2a). Focus or text
 * shows the results below it; clear, or the keyboard closing on an empty field, returns to the normal form.
 */
@Composable
internal fun mealSearchField(
    search: MealSearchState,
    hasComponents: Boolean,
    controller: MealFormController,
    enabled: Boolean,
    searching: Boolean,
) {
    val focusManager = LocalFocusManager.current
    var hasFocus by remember { mutableStateOf(false) }
    releaseFocusWithTheSearch(search, hasFocus)
    val requester = focusRequesterOfANewField(search.focused)
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = DdiaryDimensions.minTouchTarget)
            .background(scheme.surfaceContainer, RoundedCornerShape(FIELD_CORNER))
            .padding(start = if (searching) 0.dp else DdiaryDimensions.space3),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        leadingIcon(searching, enabled, controller::onSearchClosed)
        BasicTextField(
            value = search.query,
            onValueChange = controller::onSearchChanged,
            modifier = Modifier
                .weight(1f)
                .semantics(mergeDescendants = true) {}
                .heightIn(min = DdiaryDimensions.minTouchTarget)
                .padding(horizontal = DdiaryDimensions.space2)
                .focusRequester(requester)
                .onFocusChanged {
                    // A new node may report "not focused" before it gets the focus; that must not end the search.
                    if (it.isFocused || hasFocus) controller.onSearchFocusChanged(it.isFocused)
                    hasFocus = it.isFocused
                },
            enabled = enabled,
            singleLine = true,
            textStyle = MaterialTheme.typography.bodyMedium.copy(color = scheme.onSurface),
            cursorBrush = SolidColor(scheme.primary),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
            decorationBox = { innerTextField ->
                Box(
                    modifier = Modifier.heightIn(min = DdiaryDimensions.minTouchTarget),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    if (search.query.isEmpty()) {
                        searchPlaceholder(hasComponents)
                    }
                    innerTextField()
                }
            },
        )
        if (search.query.isNotEmpty()) {
            clearQueryButton(
                clear = stringResource(R.string.meal_search_clear),
                enabled = enabled,
                onClick = controller::onSearchClosed,
            )
        }
    }
}

/**
 * The keyboard closing on an empty field, or the search ending, releases the focus, but only this field's: the name
 * field of a title-only meal can empty the query too.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun releaseFocusWithTheSearch(search: MealSearchState, hasFocus: Boolean) {
    val focusManager = LocalFocusManager.current
    val imeVisible = WindowInsets.isImeVisible
    var imeWasVisible by remember { mutableStateOf(false) }
    LaunchedEffect(imeVisible) {
        val keyboardClosed = imeWasVisible && !imeVisible
        if (keyboardClosed && hasFocus && search.query.isEmpty()) focusManager.clearFocus()
        imeWasVisible = imeVisible
    }
    LaunchedEffect(search.active) { if (!search.active && hasFocus) focusManager.clearFocus() }
}

/** "Add more" opens the search before the field exists: the new field takes the focus and the keyboard. */
@Composable
private fun focusRequesterOfANewField(searchFocused: Boolean): FocusRequester {
    val keyboard = LocalSoftwareKeyboardController.current
    val requester = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        if (searchFocused) {
            requester.requestFocus()
            keyboard?.show()
        }
    }
    return requester
}

/** The magnifier, or on the search screen the way back to the form. */
@Composable
private fun leadingIcon(searching: Boolean, enabled: Boolean, onBack: () -> Unit) {
    if (searching) {
        backButton(enabled = enabled, onClick = onBack)
    } else {
        searchGlyph(modifier = Modifier.clearAndSetSemantics {})
    }
}

@Composable
private fun searchPlaceholder(hasComponents: Boolean) {
    Text(
        text = stringResource(if (hasComponents) R.string.meal_search_add_more else R.string.meal_search_entry),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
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

/** The leading back arrow of the search screen: clears the text and returns to the form. */
@Composable
private fun backButton(enabled: Boolean, onClick: () -> Unit) {
    val back = stringResource(R.string.meal_search_back)
    val color = MaterialTheme.colorScheme.onSurfaceVariant
    Box(
        modifier = Modifier
            .size(DdiaryDimensions.minTouchTarget)
            .semantics { contentDescription = back }
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.size(SEARCH_GLYPH_SIZE)) {
            val stroke = GLYPH_STROKE.toPx()
            val tip = Offset(size.width * CROSS_INSET, size.height / 2)
            listOf(
                Offset(size.width * (1 - CROSS_INSET), size.height / 2),
                Offset(size.width / 2, size.height * CROSS_INSET),
                Offset(size.width / 2, size.height * (1 - CROSS_INSET)),
            ).forEach { end -> drawLine(color, tip, end, stroke, StrokeCap.Round) }
        }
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
internal fun crossGlyph(extent: Dp, color: Color) {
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
