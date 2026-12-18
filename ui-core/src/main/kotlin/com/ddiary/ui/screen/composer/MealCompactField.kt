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

/** A section caption of the meal form: small text in the secondary colour. */
@Composable
internal fun mealSectionLabel(text: String, modifier: Modifier = Modifier, isHeading: Boolean = false) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = if (isHeading) modifier.semantics { heading() } else modifier,
    )
}

/**
 * The meal form's text field in the density of prototype v9: about 40 dp high, 14 sp text, 11 sp floating label.
 * The label and placeholder are merged into the field's semantics like in a Material field.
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
    // The decoration reads its label and placeholder sizes from bodyLarge and bodySmall; use the compact ones.
    val compact = typography.copy(bodyLarge = typography.bodyMedium, bodySmall = typography.labelSmall)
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
            textStyle = typography.bodyMedium.copy(color = scheme.onSurface),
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
                    label = config.label?.let { { Text(text = it) } },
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

/** [mealCompactField] for a decimal number; Done closes the keyboard. */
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
            isError = isError,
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
