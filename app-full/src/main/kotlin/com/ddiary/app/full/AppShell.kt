package com.ddiary.app.full

import androidx.compose.runtime.Composable
import com.ddiary.ui.screen.composer.ComposerViewModel
import com.ddiary.ui.screen.home.HomeViewModel
import com.ddiary.ui.shell.appShell as sharedAppShell

/** The full edition shell wiring; Analytics joins in EP05 (T11.10). */
@Composable
internal fun appShell(homeViewModel: HomeViewModel, composerViewModel: ComposerViewModel) {
    sharedAppShell(homeViewModel = homeViewModel, composerViewModel = composerViewModel)
}
