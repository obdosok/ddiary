package com.ddiary.app.full

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import com.ddiary.ui.screen.composer.ComposerViewModel

/** The full-screen overlays over the shell (sensor, glucose alerts, model parameters); true while one is open. */
@Composable
internal fun shellOverlayOpen(
    cgm: CgmDirectShell,
    snackbarHostState: SnackbarHostState,
    settings: SettingsViewModels,
    composerViewModel: ComposerViewModel,
): Boolean = cgmDirectOverlay(cgm, snackbarHostState, settings, composerViewModel) ||
    alertSettingsOverlay(settings) ||
    modelParametersOverlay(snackbarHostState, settings)
