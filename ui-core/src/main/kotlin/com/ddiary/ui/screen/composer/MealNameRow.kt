package com.ddiary.ui.screen.composer

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import com.ddiary.ui.R
import com.ddiary.ui.theme.DdiaryDimensions
import com.ddiary.ui.theme.DdiaryTypography

/** Test tag of the name value in the closed row and of the name field. */
internal const val MEAL_NAME_TAG = "meal_name"

/** The first row of the Added group: the meal name, a text field after a tap (UI spec 0003 section 2a, T10.86). */
@Composable
internal fun mealNameRow(state: MealFormUiState, controller: MealFormController, enabled: Boolean) {
    var editing by remember { mutableStateOf(false) }
    if (editing && enabled) {
        nameField(state, controller, onClosed = { editing = false })
    } else {
        closedNameRow(state, onClick = { editing = true }.takeIf { enabled })
    }
}

@Composable
private fun closedNameRow(state: MealFormUiState, onClick: (() -> Unit)?) {
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val clickable = if (onClick == null) Modifier else Modifier.clickable(role = Role.Button, onClick = onClick)
    groupRow(modifier = clickable) {
        Column(modifier = Modifier.weight(1f)) {
            mealSectionLabel(stringResource(R.string.meal_name_caption))
            Text(
                text = state.description.ifBlank { state.mealText() },
                style = typography.body,
                color = if (state.description.isBlank()) muted else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.testTag(MEAL_NAME_TAG),
            )
        }
        Icon(
            painter = painterResource(R.drawable.ic_meal_edit),
            contentDescription = stringResource(R.string.meal_name_edit),
            tint = muted,
        )
    }
}

/** Opens with the keyboard and the cursor at the end; Done or losing the focus closes it. */
@Composable
private fun nameField(state: MealFormUiState, controller: MealFormController, onClosed: () -> Unit) {
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val tracker = LocalNameFieldTracker.current
    val requester = remember { FocusRequester() }
    var hadFocus by remember { mutableStateOf(false) }
    var value by remember {
        mutableStateOf(TextFieldValue(state.description, TextRange(state.description.length)))
    }
    LaunchedEffect(Unit) {
        requester.requestFocus()
        keyboard?.show()
    }
    DisposableEffect(tracker) { onDispose { tracker?.fieldBounds = null } }
    val scheme = MaterialTheme.colorScheme
    val style = DdiaryTypography.from(MaterialTheme.typography).body
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = DdiaryDimensions.minTouchTarget)
            .padding(horizontal = DdiaryDimensions.space3, vertical = DdiaryDimensions.space1),
    ) {
        mealSectionLabel(stringResource(R.string.meal_name_caption))
        BasicTextField(
            value = value,
            onValueChange = {
                val changed = it.text != value.text
                value = it
                if (changed) controller.onDescriptionChanged(it.text)
            },
            modifier = Modifier
                .fillMaxWidth()
                .testTag(MEAL_NAME_TAG)
                .focusRequester(requester)
                .onGloballyPositioned { tracker?.fieldBounds = it.boundsInWindow() }
                .onFocusChanged {
                    if (it.isFocused) hadFocus = true else if (hadFocus) onClosed()
                },
            singleLine = true,
            textStyle = style.copy(color = scheme.onSurface),
            cursorBrush = SolidColor(scheme.primary),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
            decorationBox = { innerTextField ->
                if (value.text.isEmpty()) Text(text = state.mealText(), style = style, color = scheme.onSurfaceVariant)
                innerTextField()
            },
        )
    }
}
