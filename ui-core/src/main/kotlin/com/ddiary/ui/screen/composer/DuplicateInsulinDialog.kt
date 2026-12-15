package com.ddiary.ui.screen.composer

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
import com.ddiary.domain.insulin.InsulinCategory
import com.ddiary.ui.R
import com.ddiary.ui.theme.DdiaryDimensions
import com.ddiary.ui.theme.DdiaryTypography

/**
 * Neutral possible-duplicate question; "Don't save" is the safe choice and is focused first
 * (docs/specs/ui/0002-manual-insulin-logging.md section 4).
 */
@Composable
internal fun duplicateInsulinDialog(
    prompt: InsulinDuplicatePrompt,
    onDontSave: () -> Unit,
    onSave: () -> Unit,
) {
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    val dontSaveFocus = remember { FocusRequester() }
    val typeLabel = stringResource(
        when (prompt.category) {
            InsulinCategory.BOLUS -> R.string.insulin_type_bolus
            InsulinCategory.BASAL -> R.string.insulin_type_basal
        },
    )
    val doseWithUnit = stringResource(R.string.unit_insulin_value, prompt.doseText)
    val messageRes = if (prompt.fromNfcPen) {
        R.string.insulin_duplicate_message_nfc
    } else {
        R.string.insulin_duplicate_message_recorded
    }
    AlertDialog(
        onDismissRequest = onDontSave,
        title = { Text(text = stringResource(R.string.insulin_duplicate_title), style = typography.title) },
        text = { Text(text = stringResource(messageRes, typeLabel, doseWithUnit, prompt.timeText)) },
        confirmButton = {
            TextButton(
                onClick = onSave,
                modifier = Modifier.heightIn(min = DdiaryDimensions.minTouchTarget),
            ) {
                Text(text = stringResource(R.string.insulin_duplicate_save), style = typography.label)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDontSave,
                modifier = Modifier
                    .heightIn(min = DdiaryDimensions.minTouchTarget)
                    .focusRequester(dontSaveFocus),
            ) {
                Text(text = stringResource(R.string.insulin_duplicate_dont_save), style = typography.label)
            }
        },
    )
    LaunchedEffect(dontSaveFocus) { dontSaveFocus.requestFocus() }
}
