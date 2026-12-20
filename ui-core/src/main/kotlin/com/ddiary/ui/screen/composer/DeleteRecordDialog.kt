package com.ddiary.ui.screen.composer

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import com.ddiary.domain.SourceId
import com.ddiary.domain.insulin.InsulinCategory
import com.ddiary.ui.R
import com.ddiary.ui.theme.DdiaryDimensions
import com.ddiary.ui.theme.DdiaryTypography

/**
 * Delete confirmation of the record editor; "Cancel" is the safe choice and is focused first
 * (docs/specs/ui/0004-history-and-edit.md sections 4 and 7).
 */
@Composable
internal fun deleteRecordDialog(
    prompt: DeleteRecordPrompt,
    onCancel: () -> Unit,
    onConfirm: () -> Unit,
) {
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    val cancelFocus = remember { FocusRequester() }
    val recordText = recordText(prompt)
    val sourceNote = when {
        prompt is DeleteRecordPrompt.Activity ->
            R.string.delete_message_activity_imported.takeIf { prompt.source != SourceId.MANUAL }
        prompt.source == SourceId.NFC_PEN -> R.string.delete_message_source_nfc
        prompt.source == SourceId.LOCAL_COMPANION -> R.string.delete_message_source_companion
        else -> null
    }
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text(text = stringResource(R.string.delete_title), style = typography.title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(DdiaryDimensions.space2)) {
                Text(text = stringResource(R.string.delete_message, recordText, prompt.timeText))
                if (sourceNote != null) Text(text = stringResource(sourceNote))
            }
        },
        confirmButton = {
            TextButton(
                onClick = onConfirm,
                modifier = Modifier.heightIn(min = DdiaryDimensions.minTouchTarget),
            ) {
                Text(text = stringResource(R.string.delete_confirm), style = typography.label)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onCancel,
                modifier = Modifier
                    .heightIn(min = DdiaryDimensions.minTouchTarget)
                    .focusRequester(cancelFocus),
            ) {
                Text(text = stringResource(R.string.common_cancel), style = typography.label)
            }
        },
    )
    LaunchedEffect(cancelFocus) { cancelFocus.requestFocus() }
}

@Composable
private fun recordText(prompt: DeleteRecordPrompt): String = when (prompt) {
    is DeleteRecordPrompt.Glucose -> prompt.valueText
    is DeleteRecordPrompt.Meal -> prompt.carbsText?.let { stringResource(R.string.delete_record_meal, it) }
        ?: stringResource(R.string.delete_record_meal_no_carbs)
    is DeleteRecordPrompt.Activity -> stringResource(
        R.string.delete_record_activity,
        stringResource(prompt.type.labelRes),
        stringResource(R.string.activity_duration_minutes, prompt.minutes),
    )
    is DeleteRecordPrompt.Insulin -> stringResource(
        R.string.delete_record_insulin,
        stringResource(
            when (prompt.category) {
                InsulinCategory.BOLUS -> R.string.insulin_type_bolus
                InsulinCategory.BASAL -> R.string.insulin_type_basal
            },
        ),
        stringResource(R.string.unit_insulin_value, prompt.doseText),
    )
}
