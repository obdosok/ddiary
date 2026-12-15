package com.ddiary.ui.screen.composer

import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.res.stringResource
import com.ddiary.ui.R
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * Shows the composer's one-shot "Saved" and "Record deleted" snackbars with "Undo" and routes the
 * action back to the state holder; a later effect replaces the shown snackbar and its pending undo
 * (docs/specs/ui/0013-home-and-app-shell.md section 3; docs/specs/ui/0004-history-and-edit.md
 * section 4).
 */
@Composable
fun composerSnackbarHost(viewModel: ComposerViewModel, snackbarHostState: SnackbarHostState) {
    val savedText = stringResource(R.string.composer_saved)
    val deletedText = stringResource(R.string.delete_done)
    val undoText = stringResource(R.string.common_undo)
    LaunchedEffect(viewModel.effects, savedText, deletedText, undoText) {
        var snackbarJob: Job? = null
        viewModel.effects.collect { effect ->
            snackbarJob?.cancel()
            val message = when (effect) {
                ComposerUiEffect.Saved -> savedText
                ComposerUiEffect.Deleted -> deletedText
            }
            snackbarJob = launch {
                val result = snackbarHostState.showSnackbar(
                    message = message,
                    actionLabel = undoText,
                    duration = SnackbarDuration.Short,
                )
                if (result == SnackbarResult.ActionPerformed) viewModel.recordActions.onUndo()
            }
        }
    }
}
