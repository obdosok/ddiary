package com.ddiary.ui.screen.settings

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.LifecycleResumeEffect

/**
 * App-shell host of the Background updates state holder: re-reads the system state on every resume
 * and launches the notification permission request (UI spec 0015 section 2).
 */
@Composable
fun backgroundHost(viewModel: BackgroundSettingsViewModel) {
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        viewModel.onNotificationPermissionResult(granted)
    }
    LifecycleResumeEffect(viewModel) {
        viewModel.onResumed()
        onPauseOrDispose {}
    }
    LaunchedEffect(viewModel, launcher) {
        viewModel.effects.collect { effect ->
            when (effect) {
                BackgroundUiEffect.RequestNotificationPermission ->
                    launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }
}
