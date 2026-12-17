package com.ddiary.ui.screen.settings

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

/** New companion installation callback: Import confirms and syncs, Not now does nothing (UI spec 0006). */
@Composable
fun newSourceInstallationDialog(
    onNotNow: () -> Unit,
    onImport: () -> Unit,
) {
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    val notNowFocus = remember { FocusRequester() }
    AlertDialog(
        onDismissRequest = onNotNow,
        title = {
            Text(text = stringResource(R.string.new_source_title), style = typography.title)
        },
        text = {
            Text(text = stringResource(R.string.new_source_message))
        },
        confirmButton = {
            TextButton(
                onClick = onImport,
                modifier = Modifier.heightIn(min = DdiaryDimensions.minTouchTarget),
            ) {
                Text(text = stringResource(R.string.new_source_import), style = typography.label)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onNotNow,
                modifier = Modifier
                    .heightIn(min = DdiaryDimensions.minTouchTarget)
                    .focusRequester(notNowFocus),
            ) {
                Text(text = stringResource(R.string.new_source_not_now), style = typography.label)
            }
        },
    )
    LaunchedEffect(notNowFocus) { notNowFocus.requestFocus() }
}
