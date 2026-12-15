package com.ddiary.app.store

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.ddiary.ui.screen.composer.ComposerUiEffect
import com.ddiary.ui.screen.composer.ComposerViewModel
import com.ddiary.ui.screen.composer.composerSavedMessage
import com.ddiary.ui.screen.composer.composerSheet
import com.ddiary.ui.screen.history.HistoryActions
import com.ddiary.ui.screen.history.HistoryViewModel
import com.ddiary.ui.screen.history.historyScreen
import com.ddiary.ui.screen.home.HomeActions
import com.ddiary.ui.screen.home.HomeViewModel
import com.ddiary.ui.screen.home.homeScreen
import com.ddiary.ui.screen.settings.SettingsAbout
import com.ddiary.ui.screen.settings.SettingsActions
import com.ddiary.ui.screen.settings.SettingsViewModel
import com.ddiary.ui.screen.settings.settingsHost
import com.ddiary.ui.shell.BottomBarConfig
import com.ddiary.ui.shell.LevelABottomBarItems
import com.ddiary.ui.shell.shellScaffold

/**
 * Store edition shell: destination state, back handling, the composer sheet, and the Saved snackbar
 * (docs/specs/ui/0013-home-and-app-shell.md). Level B/F destinations stay absent by build-time omission.
 */
@Composable
internal fun appShell(
    homeViewModel: HomeViewModel,
    historyViewModel: HistoryViewModel,
    composerViewModel: ComposerViewModel,
    settingsViewModel: SettingsViewModel,
    shellViewModel: ShellViewModel = viewModel(),
) {
    val destination by shellViewModel.destination.collectAsStateWithLifecycle()
    val homeState by homeViewModel.state.collectAsStateWithLifecycle()
    val historyState by historyViewModel.state.collectAsStateWithLifecycle()
    val composerState by composerViewModel.state.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val saveableStateHolder = rememberSaveableStateHolder()
    val savedText = composerSavedMessage()

    BackHandler(enabled = destination != ShellDestination.HOME && !composerState.isOpen) {
        shellViewModel.onBack()
    }
    LaunchedEffect(composerViewModel.effects, savedText) {
        composerViewModel.effects.collect { effect ->
            if (effect is ComposerUiEffect.Saved) {
                snackbarHostState.showSnackbar(message = savedText, duration = SnackbarDuration.Short)
            }
        }
    }

    shellScaffold(
        bottomBar = BottomBarConfig(
            selectedItem = destination.barItem,
            items = ShellDestination.entries.map { it.barItem },
            onItemSelected = { item ->
                ShellDestination.entries.firstOrNull { it.barItem == item }?.let(shellViewModel::onDestinationSelected)
            },
            onAddClicked = composerViewModel::onOpened,
        ),
        snackbarHostState = snackbarHostState,
    ) { contentPadding ->
        saveableStateHolder.SaveableStateProvider(destination.name) {
            when (destination) {
                ShellDestination.HOME -> homeScreen(
                    state = homeState,
                    actions = HomeActions(
                        onRetryLoad = homeViewModel::onRetryLoad,
                        onFullHistoryClick = { shellViewModel.onDestinationSelected(ShellDestination.HISTORY) },
                        onMinuteTick = homeViewModel::onMinuteTick,
                    ),
                    contentPadding = contentPadding,
                )
                ShellDestination.HISTORY -> historyScreen(
                    state = historyState,
                    actions = HistoryActions(
                        onRetryLoad = historyViewModel::onRetryLoad,
                        onLoadEarlier = historyViewModel::onLoadEarlier,
                    ),
                    contentPadding = contentPadding,
                )
                ShellDestination.SETTINGS -> settingsDestination(
                    settingsViewModel = settingsViewModel,
                    contentPadding = contentPadding,
                )
            }
        }
    }
    if (composerState.isOpen) {
        composerSheet(composerViewModel)
    }
}

@Composable
private fun settingsDestination(
    settingsViewModel: SettingsViewModel,
    contentPadding: PaddingValues,
) {
    val state by settingsViewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    settingsHost(
        state = state,
        actions = SettingsActions(
            onDisplayUnitSelected = settingsViewModel::onDisplayUnitSelected,
            onLanguageClick = { openAppLanguageSettings(context) },
        ),
        language = currentSettingsLanguage(context),
        about = SettingsAbout(
            appName = stringResource(R.string.app_name),
            versionText = appVersionText(context),
        ),
        contentPadding = contentPadding,
    )
}
