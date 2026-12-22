package com.ddiary.app.store

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.ddiary.ingest.healthconnect.HealthConnectPermissions
import com.ddiary.ingest.healthconnect.HealthConnectSystem
import com.ddiary.ui.screen.settings.HealthConnectAvailability
import com.ddiary.ui.screen.settings.HealthConnectSourceActions
import com.ddiary.ui.screen.settings.HealthConnectSourceDependencies
import com.ddiary.ui.screen.settings.HealthConnectSourceUiState
import com.ddiary.ui.screen.settings.HealthConnectSourceViewModel
import com.ddiary.ui.screen.settings.healthConnectSourceViewModelFactory

internal class HealthConnectSourceBinding(
    val state: HealthConnectSourceUiState = HealthConnectSourceUiState(),
    val actions: HealthConnectSourceActions = HealthConnectSourceActions(),
)

private val ALL_PERMISSIONS = HealthConnectPermissions.required + HealthConnectPermissions.sleepRequired

/**
 * Wires the Health Connect row of Settings → Data sources (UI spec 0018): availability and
 * permissions come from the platform client, the row re-checks both on resume, Allow launches the
 * system permission screen for the four read permissions (activity and sleep).
 */
@Composable
internal fun rememberHealthConnectSource(): HealthConnectSourceBinding {
    val context = LocalContext.current
    val application = context.applicationContext as DdiaryApplication
    val system = remember(context) { HealthConnectSystem(context.applicationContext) }
    val viewModel: HealthConnectSourceViewModel = viewModel(
        key = "health-connect-source",
        factory = remember(application, system) {
            healthConnectSourceViewModelFactory(application.healthConnectSourceDependencies(system))
        },
    )
    val state by viewModel.state.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.onResumed() }
    val permissionLauncher = rememberLauncherForActivityResult(HealthConnectSystem.permissionContract()) {
        viewModel.onPermissionResult()
    }
    val actions = remember(viewModel, system, permissionLauncher) {
        HealthConnectSourceActions(
            onInstall = { system.openStorePage() },
            onAllow = { permissionLauncher.launch(ALL_PERMISSIONS) },
            onOpenSettings = { system.openSettings() },
            onRefresh = viewModel::onRefresh,
        )
    }
    return HealthConnectSourceBinding(state, actions)
}

private fun DdiaryApplication.healthConnectSourceDependencies(
    system: HealthConnectSystem,
): HealthConnectSourceDependencies = HealthConnectSourceDependencies(
    availability = {
        when (system.status()) {
            HealthConnectSystem.Status.Available -> HealthConnectAvailability.Installed
            HealthConnectSystem.Status.UpdateRequired -> HealthConnectAvailability.NeedsUpdate
            HealthConnectSystem.Status.Unavailable -> HealthConnectAvailability.NotInstalled
        }
    },
    hasPermissions = { system.hasPermissions() },
    hasSleepPermission = { system.hasSleepPermission() },
    syncHealthConnect = { traceId -> sync.refreshHealthConnect(traceId) },
    observeSyncStatus = { source -> sync.observeSyncStatus(source) },
    idGenerator = logging.idGenerator,
    clock = logging.clock,
    logger = logging.logger,
)
