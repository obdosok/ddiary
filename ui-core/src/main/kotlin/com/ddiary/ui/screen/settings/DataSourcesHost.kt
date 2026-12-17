package com.ddiary.ui.screen.settings

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ddiary.ui.R

/**
 * App-shell host of the Data sources state holder: shows the new-installation dialog over any
 * screen and the one-shot sync result snackbars (UI spec 0006 sections 3-4).
 */
@Composable
fun dataSourcesHost(viewModel: DataSourcesViewModel, snackbarHostState: SnackbarHostState) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val resources = LocalContext.current.resources
    val upToDate = stringResource(R.string.sync_up_to_date)
    val notResponding = stringResource(R.string.sync_not_responding)
    val failed = stringResource(R.string.sync_failed)
    LaunchedEffect(viewModel, resources, upToDate, notResponding, failed) {
        viewModel.effects.collect { effect ->
            val message = when (effect) {
                is DataSourcesUiEffect.Synced ->
                    resources.getQuantityString(R.plurals.sync_done, effect.written, effect.written)
                DataSourcesUiEffect.UpToDate -> upToDate
                DataSourcesUiEffect.Unreachable -> notResponding
                DataSourcesUiEffect.Failed -> failed
            }
            snackbarHostState.showSnackbar(message)
        }
    }
    if (state.showNewSourceDialog) {
        newSourceInstallationDialog(
            onNotNow = viewModel::onNotNowClicked,
            onImport = viewModel::onImportClicked,
        )
    }
}
