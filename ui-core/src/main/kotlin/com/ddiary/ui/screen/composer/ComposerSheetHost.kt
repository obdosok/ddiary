package com.ddiary.ui.screen.composer

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import com.ddiary.domain.EventTime

/**
 * The composer sheet as the app shell hosts it. [onOpenAiSettings] opens the AI settings behind the sheet for the
 * "Set up AI" dialog; a form with changes then stays behind the discard dialog (UI spec 0003 section 9).
 */
@Composable
fun composerSheet(
    viewModel: ComposerViewModel,
    onShowOnChart: ((EventTime) -> Unit)? = null,
    onOpenAiSettings: (() -> Unit)? = null,
) {
    val openSettings = onOpenAiSettings?.let { open ->
        {
            open()
            viewModel.onDismissRequested()
            Unit
        }
    }
    CompositionLocalProvider(LocalOpenAiSettings provides openSettings) {
        composerSheetFrame(viewModel, onShowOnChart)
    }
}
