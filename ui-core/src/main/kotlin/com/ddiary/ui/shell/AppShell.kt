package com.ddiary.ui.shell

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.ddiary.ui.R
import com.ddiary.ui.screen.composer.ComposerUiEffect
import com.ddiary.ui.screen.composer.ComposerViewModel
import com.ddiary.ui.screen.composer.composerSheet
import com.ddiary.ui.screen.home.HomeActions
import com.ddiary.ui.screen.home.HomeViewModel
import com.ddiary.ui.screen.home.homeScreen
import com.ddiary.ui.theme.DdiaryColors

/**
 * Shared Level A app shell: scaffold with the bottom bar, Compose navigation state, back handling,
 * Home/placeholder destinations, the composer sheet, and the Saved snackbar
 * (docs/specs/ui/0013-home-and-app-shell.md). Each app wires its own AppShell around this.
 */
@Composable
fun appShell(
    homeViewModel: HomeViewModel,
    composerViewModel: ComposerViewModel,
    shellViewModel: ShellViewModel = viewModel(),
) {
    val destination by shellViewModel.destination.collectAsStateWithLifecycle()
    val homeState by homeViewModel.state.collectAsStateWithLifecycle()
    val composerState by composerViewModel.state.collectAsStateWithLifecycle()
    val colors = DdiaryColors.from(MaterialTheme.colorScheme)
    val snackbarHostState = remember { SnackbarHostState() }
    val savedText = stringResource(R.string.composer_saved)

    BackHandler(enabled = destination != ShellDestination.HOME && !composerState.isOpen) {
        shellViewModel.onBackToHome()
    }
    LaunchedEffect(composerViewModel.effects, savedText) {
        composerViewModel.effects.collect { effect ->
            if (effect is ComposerUiEffect.Saved) {
                snackbarHostState.showSnackbar(message = savedText, duration = SnackbarDuration.Short)
            }
        }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = colors.screenBackground,
        bottomBar = {
            bottomBar(
                selected = destination,
                onDestinationSelected = shellViewModel::onDestinationSelected,
                onAddClicked = composerViewModel::onOpened,
            )
        },
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
    ) { innerPadding ->
        when (destination) {
            ShellDestination.HOME -> homeScreen(
                state = homeState,
                actions = HomeActions(
                    onRetryLoad = homeViewModel::onRetryLoad,
                    onFullHistoryClick = { shellViewModel.onDestinationSelected(ShellDestination.HISTORY) },
                    onMinuteTick = homeViewModel::onMinuteTick,
                ),
                contentPadding = innerPadding,
            )
            ShellDestination.HISTORY -> placeholderScreen(
                titleRes = R.string.nav_history,
                contentPadding = innerPadding,
            )
            ShellDestination.SETTINGS -> placeholderScreen(
                titleRes = R.string.nav_settings,
                contentPadding = innerPadding,
            )
        }
    }
    if (composerState.isOpen) {
        composerSheet(composerViewModel)
    }
}
