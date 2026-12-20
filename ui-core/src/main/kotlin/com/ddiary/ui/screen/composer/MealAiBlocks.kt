package com.ddiary.ui.screen.composer

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.ddiary.mealai.MealConfidence
import com.ddiary.ui.R
import com.ddiary.ui.theme.DdiaryColors
import com.ddiary.ui.theme.DdiaryDimensions
import com.ddiary.ui.theme.DdiaryTypography

private val PLACEHOLDER_HEIGHT = 40.dp
private val PLACEHOLDER_CORNER = 8.dp
private const val PLACEHOLDER_ROWS = 2

/** B1: "AI is parsing ..." with two placeholder rows and "Cancel parsing"; announced to screen readers. */
@Composable
internal fun aiParsingBlock(state: MealFormUiState, controller: MealFormController) {
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    formGroup(caption = null) {
        if (state.photos.isNotEmpty()) mealPhotoRows(state, controller, launcher = null)
        groupRow(modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }) {
            Text(
                text = aiParsingText(state.search.query.trim()),
                style = typography.body,
                modifier = Modifier.weight(1f),
            )
            cancelParsingButton(controller)
        }
        repeat(PLACEHOLDER_ROWS) {
            groupDivider()
            groupRow {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = PLACEHOLDER_HEIGHT)
                        .background(
                            MaterialTheme.colorScheme.surfaceVariant,
                            RoundedCornerShape(PLACEHOLDER_CORNER),
                        ),
                )
            }
        }
    }
}

/** "AI is parsing "<text>"", or "AI is parsing the photo" when only photos were sent. */
@Composable
private fun aiParsingText(text: String): String =
    if (text.isEmpty()) stringResource(R.string.ai_parsing_photo) else stringResource(R.string.ai_parsing, text)

/** The meal name at the top of the AI block; a tap shows the model's confidence and assumptions (B2). */
@Composable
internal fun aiDraftHead(name: String, version: MealAiVersion) {
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    val colors = DdiaryColors.from(MaterialTheme.colorScheme)
    var open by rememberSaveable { mutableStateOf(false) }
    groupRow(onClick = { open = !open }) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = name, style = typography.body, maxLines = 1)
            if (open) {
                val confidence = stringResource(version.confidence.labelRes())
                Text(text = confidence, style = typography.meta, color = colors.glucoseUnit)
                if (version.notes.isNotBlank()) {
                    Text(text = version.notes, style = typography.meta, color = colors.glucoseUnit)
                }
            }
        }
    }
    groupDivider()
}

private fun MealConfidence.labelRes(): Int = when (this) {
    MealConfidence.HIGH -> R.string.ai_confidence_high
    MealConfidence.MEDIUM -> R.string.ai_confidence_medium
    MealConfidence.LOW -> R.string.ai_confidence_low
}

/** A row the last refinement changed: tinted and announced (B3). */
@Composable
internal fun aiChangedRow(changed: Boolean, content: @Composable () -> Unit) {
    val mark = if (changed) {
        Modifier
            .background(MaterialTheme.colorScheme.tertiaryContainer)
            .semantics { liveRegion = LiveRegionMode.Polite }
    } else {
        Modifier
    }
    Box(modifier = mark) { content() }
}

/** The last line of the Added block: the refine input, the last turn with "Undo", or the wait (B2, B3). */
@Composable
internal fun aiRefineLine(
    ai: MealAiState,
    controller: MealFormController,
    enabled: Boolean,
    hasPhotos: Boolean,
) {
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    val turn = ai.current?.turn
    if (ai.inFlight) {
        groupRow(modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }) {
            Text(text = aiParsingText(ai.sourceText), style = typography.meta, modifier = Modifier.weight(1f))
            cancelParsingButton(controller)
        }
        return
    }
    if (turn != null) {
        groupRow {
            Text(
                text = stringResource(R.string.ai_refine_you, turn),
                style = typography.meta,
                modifier = Modifier.weight(1f),
            )
            TextButton(
                onClick = controller::onRefineUndone,
                modifier = Modifier.heightIn(min = DdiaryDimensions.minTouchTarget),
            ) {
                Text(text = stringResource(R.string.ai_refine_undo), style = typography.label)
            }
        }
    }
    if (ai.canRefine) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = ai.refineText,
                onValueChange = controller::onRefineTextChanged,
                enabled = enabled,
                singleLine = true,
                placeholder = {
                    Text(text = stringResource(R.string.ai_refine_hint), style = typography.meta, maxLines = 1)
                },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = { controller.onRefineSent() }),
                modifier = Modifier.weight(1f).padding(DdiaryDimensions.space2),
            )
            TextButton(
                onClick = controller::onRefineSent,
                enabled = enabled && ai.canSend(ai.refineText.trim(), hasPhotos),
                modifier = Modifier.heightIn(min = DdiaryDimensions.minTouchTarget),
            ) {
                Text(text = stringResource(R.string.ai_refine_send), style = typography.label)
            }
        }
    }
}

@Composable
private fun cancelParsingButton(controller: MealFormController) {
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    TextButton(
        onClick = controller::onParseCancelled,
        modifier = Modifier.heightIn(min = DdiaryDimensions.minTouchTarget),
    ) {
        Text(text = stringResource(R.string.ai_parse_cancel), style = typography.label)
    }
}
