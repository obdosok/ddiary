package com.ddiary.ui.screen.composer

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ddiary.ui.theme.DdiaryDimensions

private val FIELD_MIN_HEIGHT = 40.dp
private const val EMPTY_NUMBER = "\u2014"

/** A section caption of the meal form: small text in the secondary colour. */
@Composable
internal fun mealSectionLabel(
    text: String,
    modifier: Modifier = Modifier,
    isHeading: Boolean = false,
    singleLine: Boolean = false,
) {
    Text(
        text = text,
        maxLines = if (singleLine) 1 else Int.MAX_VALUE,
        overflow = if (singleLine) TextOverflow.Ellipsis else TextOverflow.Clip,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = if (isHeading) modifier.semantics { heading() } else modifier,
    )
}

/**
 * The meal form's text field in the density of prototype v9: about 40 dp high, 14 sp text. The caption
 * belongs to the group above; the field has at most a placeholder, shown while it is empty, never a floating label.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun mealCompactField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    config: MealFieldConfig = MealFieldConfig(),
) {
    val scheme = MaterialTheme.colorScheme
    val typography = MaterialTheme.typography
    val interactionSource = remember { MutableInteractionSource() }
    val singleLine = config.maxLines == 1
    // The decoration reads its placeholder size from bodyLarge; use the compact one.
    val compact = typography.copy(bodyLarge = typography.bodyMedium)
    MaterialTheme(typography = compact) {
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = modifier
                .semantics(mergeDescendants = true) {}
                .heightIn(min = FIELD_MIN_HEIGHT),
            enabled = enabled,
            singleLine = singleLine,
            maxLines = config.maxLines,
            textStyle = typography.bodyMedium.copy(color = scheme.onSurface, textAlign = config.textAlign),
            cursorBrush = SolidColor(scheme.primary),
            keyboardOptions = config.keyboardOptions,
            keyboardActions = config.keyboardActions,
            interactionSource = interactionSource,
            decorationBox = { innerTextField ->
                OutlinedTextFieldDefaults.DecorationBox(
                    value = value,
                    innerTextField = innerTextField,
                    enabled = enabled,
                    singleLine = singleLine,
                    visualTransformation = VisualTransformation.None,
                    interactionSource = interactionSource,
                    isError = config.isError,
                    placeholder = config.placeholder?.let { { Text(text = it) } },
                    contentPadding = PaddingValues(DdiaryDimensions.space2),
                    colors = if (config.flat) {
                        OutlinedTextFieldDefaults.colors(unfocusedBorderColor = Color.Transparent)
                    } else {
                        OutlinedTextFieldDefaults.colors()
                    },
                )
            },
        )
    }
}

/** A flat [mealCompactField] for a decimal number; Done closes the keyboard. */
@Composable
internal fun mealCompactNumberField(
    value: String,
    onValueChange: (String) -> Unit,
    enabled: Boolean,
    isError: Boolean,
    modifier: Modifier = Modifier,
) {
    val focusManager = LocalFocusManager.current
    mealCompactField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier,
        enabled = enabled,
        config = MealFieldConfig(
            placeholder = EMPTY_NUMBER,
            isError = isError,
            flat = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
        ),
    )
}

/** The label of a chip in the meal form: small text on one line. */
@Composable
internal fun mealChipText(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier,
    )
}
