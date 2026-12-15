package com.ddiary.app.store

import androidx.activity.compose.BackHandler
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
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
import com.ddiary.ui.screen.settings.SettingsActions
import com.ddiary.ui.screen.settings.SettingsRoute
import com.ddiary.ui.screen.settings.SettingsViewModel
import com.ddiary.ui.screen.settings.settingsScreen
import com.ddiary.ui.shell.BottomBarConfig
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
    val settingsState by settingsViewModel.state.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val saveableStateHolder = rememberSaveableStateHolder()
    val settingsRoute = rememberSettingsRoute(destination, composerState.isOpen) {
        if (destination == ShellDestination.HISTORY) historyViewModel.onSearchQueryChanged("")
        shellViewModel.onBack()
    }
    composerSavedSnackbar(composerViewModel, snackbarHostState)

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
                        onRecordClick = composerViewModel::onEditOpened,
                    ),
                    contentPadding = contentPadding,
                )
                ShellDestination.HISTORY -> historyScreen(
                    state = historyState,
                    actions = HistoryActions(
                        onRetryLoad = historyViewModel::onRetryLoad,
                        onLoadEarlier = historyViewModel::onLoadEarlier,
                        onSearchQueryChanged = historyViewModel::onSearchQueryChanged,
                    ),
                    contentPadding = contentPadding,
                    onRecordClick = composerViewModel::onEditOpened,
                )
                ShellDestination.SETTINGS -> settingsScreen(
                    state = settingsState, actions = SettingsActions(settingsViewModel::onDisplayUnitSelected),
                    route = settingsRoute.value, onRouteChange = { settingsRoute.value = it },
                    contentPadding = contentPadding,
                )
            }
        }
    }
    if (composerState.isOpen) composerSheet(composerViewModel)
}

@Composable
private fun composerSavedSnackbar(
    composerViewModel: ComposerViewModel,
    snackbarHostState: SnackbarHostState,
) {
    val savedText = composerSavedMessage()
    LaunchedEffect(composerViewModel.effects, savedText) {
        composerViewModel.effects.collect { effect ->
            if (effect is ComposerUiEffect.Saved) {
                snackbarHostState.showSnackbar(message = savedText, duration = SnackbarDuration.Short)
            }
        }
    }
}

@Composable
private fun rememberSettingsRoute(
    destination: ShellDestination,
    composerOpen: Boolean,
    onBack: () -> Unit,
): MutableState<SettingsRoute> {
    val settingsRoute = rememberSaveable { mutableStateOf(SettingsRoute.LIST) }
    BackHandler(enabled = destination != ShellDestination.HOME && !composerOpen) {
        if (destination == ShellDestination.SETTINGS && settingsRoute.value != SettingsRoute.LIST) {
            settingsRoute.value = SettingsRoute.LIST
        } else onBack()
    }
    return settingsRoute
}
