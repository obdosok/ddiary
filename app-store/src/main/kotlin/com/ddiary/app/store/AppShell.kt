package com.ddiary.app.store

import androidx.compose.runtime.Composable
import com.ddiary.ui.screen.composer.ComposerViewModel
import com.ddiary.ui.screen.home.HomeViewModel
import com.ddiary.ui.shell.appShell as sharedAppShell

/** The store edition shell wiring; Level B/F slots stay absent by build-time omission. */
@Composable
internal fun appShell(homeViewModel: HomeViewModel, composerViewModel: ComposerViewModel) {
    sharedAppShell(homeViewModel = homeViewModel, composerViewModel = composerViewModel)
}
