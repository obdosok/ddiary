package com.ddiary.app.store

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ddiary.ui.screen.home.BackgroundSetupCard
import com.ddiary.ui.screen.settings.BackgroundSettingsViewModel
import com.ddiary.ui.screen.settings.backgroundHost

/**
 * Hosts the Background updates state holder in the shell and returns the Home setup card while it
 * is due (UI spec 0015 section 4); "Set up" hides it for today and opens Settings.
 */
@Composable
internal fun backgroundSetupCard(
    viewModel: BackgroundSettingsViewModel,
    openSettings: () -> Unit,
): BackgroundSetupCard? {
    backgroundHost(viewModel)
    val state by viewModel.state.collectAsStateWithLifecycle()
    return state.setupCardRows.takeIf { it.isNotEmpty() }?.let { rows ->
        BackgroundSetupCard(
            rows = rows,
            onSetUp = {
                viewModel.onSetupCardHidden()
                openSettings()
            },
            onNotNow = viewModel::onSetupCardHidden,
        )
    }
}
