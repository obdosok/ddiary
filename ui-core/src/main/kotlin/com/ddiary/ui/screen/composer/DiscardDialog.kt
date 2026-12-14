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
import com.ddiary.ui.R
import com.ddiary.ui.theme.DdiaryDimensions
import com.ddiary.ui.theme.DdiaryTypography

/**
 * Discard confirmation of the composer sheet; the safe choice is focused first
 * (docs/specs/ui/0013-home-and-app-shell.md section 4).
 */
@Composable
internal fun discardDialog(onKeepEditing: () -> Unit, onDiscard: () -> Unit) {
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    val keepEditingFocus = remember { FocusRequester() }
    AlertDialog(
        onDismissRequest = onKeepEditing,
        title = { Text(text = stringResource(R.string.composer_discard_title), style = typography.title) },
        text = { Text(text = stringResource(R.string.composer_discard_message)) },
        confirmButton = {
            TextButton(
                onClick = onDiscard,
                modifier = Modifier.heightIn(min = DdiaryDimensions.minTouchTarget),
            ) {
                Text(text = stringResource(R.string.composer_discard_confirm), style = typography.label)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onKeepEditing,
                modifier = Modifier
                    .heightIn(min = DdiaryDimensions.minTouchTarget)
                    .focusRequester(keepEditingFocus),
            ) {
                Text(text = stringResource(R.string.composer_discard_keep), style = typography.label)
            }
        },
    )
    LaunchedEffect(keepEditingFocus) { keepEditingFocus.requestFocus() }
}
