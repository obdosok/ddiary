package com.ddiary.app.full

import android.Manifest
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.ddiary.domain.glucose.DisplayUnit
import com.ddiary.ui.extension.HeaderSourceLink
import com.ddiary.ui.extension.LocalHeaderSourceLabel
import com.ddiary.ui.extension.LocalHeaderSourceLink
import com.ddiary.ui.full.calibration.CalibrationViewModel
import com.ddiary.ui.full.calibration.calibrationCardRoute
import com.ddiary.ui.full.calibration.calibrationSnackbars
import com.ddiary.ui.full.cgm.DirectCgmLinks
import com.ddiary.ui.full.cgm.DirectCgmModel
import com.ddiary.ui.screen.composer.ComposerViewModel
import com.ddiary.ui.full.cgm.DirectCgmSensorViewModel
import com.ddiary.ui.full.cgm.directCgmHeaderSourceLabel
import com.ddiary.ui.full.cgm.directCgmHeaderSourceLink
import com.ddiary.ui.full.cgm.directCgmSensorRoute
import com.ddiary.domain.SourceId
import com.ddiary.ui.R as CoreR

/** The sensor screen as a shell overlay: Settings → Data sources and a Libre tag read both open it. */
@Stable
internal class CgmDirectShell(
    val viewModel: DirectCgmSensorViewModel,
    val calibration: CalibrationViewModel,
    private val wiring: CgmDirectWiring,
    private val openState: MutableState<Boolean>,
) {
    var isOpen: Boolean
        get() = openState.value
        private set(value) {
            openState.value = value
        }

    fun open() {
        isOpen = true
    }

    fun close() {
        isOpen = false
    }

    fun onBluetoothResult() = wiring.port.onBluetoothPermissionResult()

    suspend fun collectOpenRequests() {
        wiring.port.openRequests.collect {
            open()
            viewModel.onScanAgain()
        }
    }
}

@Composable
internal fun rememberCgmDirectShell(): CgmDirectShell {
    val application = LocalContext.current.applicationContext as DdiaryApplication
    val wiring = application.cgmDirect
    val viewModel: DirectCgmSensorViewModel = viewModel(key = "cgm-direct", factory = wiring.viewModelFactory)
    val calibration: CalibrationViewModel =
        viewModel(key = "calibration", factory = wiring.calibrationViewModelFactory)
    val open = rememberSaveable { mutableStateOf(false) }
    val shell = remember(viewModel, calibration, wiring, open) { CgmDirectShell(viewModel, calibration, wiring, open) }
    LaunchedEffect(shell) { shell.collectOpenRequests() }
    return shell
}

/** The model of the Data sources row; the same state holder feeds the screen. */
@Composable
internal fun CgmDirectShell.rowModel(): DirectCgmModel = viewModel.state.collectAsStateWithLifecycle().value.model

/**
 * Everything the shell shows for Direct CGM outside the Settings rows: the calibration snackbars (one
 * collector, shown on the shell's [snackbarHostState] whichever screen is up) and the sensor screen over
 * the shell. Returns true while the sensor screen is open.
 */
@Composable
internal fun cgmDirectOverlay(
    shell: CgmDirectShell,
    snackbarHostState: SnackbarHostState,
    settings: SettingsViewModels,
    composer: ComposerViewModel,
): Boolean {
    calibrationSnackbars(shell.calibration, snackbarHostState)
    val unit = settings.settings.state.collectAsStateWithLifecycle().value.displayUnit
    val openFingerstick = remember(shell, composer) {
        { recordId: String ->
            shell.close()
            composer.onEditOpened(recordId)
        }
    }
    return cgmDirectRoute(shell, snackbarHostState, unit, openFingerstick)
}

@Composable
private fun cgmDirectRoute(
    shell: CgmDirectShell,
    snackbarHostState: SnackbarHostState,
    unit: DisplayUnit,
    onOpenFingerstick: (String) -> Unit,
): Boolean {
    if (!shell.isOpen) return false
    var helpOpen by remember { mutableStateOf(false) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        shell.onBluetoothResult()
    }
    BackHandler { shell.close() }
    Scaffold(snackbarHost = { SnackbarHost(snackbarHostState) }) { padding ->
        directCgmSensorRoute(
            viewModel = shell.viewModel,
            snackbarHostState = snackbarHostState,
            links = DirectCgmLinks(
                onAllowBluetooth = { requestBluetooth(permission::launch) },
                onOpenOop2Help = { helpOpen = true },
            ),
            modifier = Modifier.padding(padding),
            belowSensorCard = { calibrationCardRoute(shell.calibration, unit, onOpenFingerstick) },
        )
    }
    if (helpOpen) {
        AlertDialog(
            onDismissRequest = { helpOpen = false },
            confirmButton = {
                TextButton(onClick = { helpOpen = false }) { Text(stringResource(CoreR.string.common_ok)) }
            },
            text = { Text(stringResource(R.string.cgm_direct_oop2_help_text)) },
        )
    }
    return true
}

private fun requestBluetooth(launch: (String) -> Unit) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) launch(Manifest.permission.BLUETOOTH_CONNECT)
}

/**
 * Gives the header's info popup the `cgm_direct` source line ("calibrated" while a correction applies,
 * UI spec 0011) and its "Sensor" link to the sensor screen (UI spec 0010).
 */
@Composable
internal fun CgmDirectShell.withHeaderSlots(content: @Composable () -> Unit) {
    val calibrated = calibration.state.collectAsStateWithLifecycle().value.model.calibrated
    val label = remember(calibrated) {
        val slot: @Composable (SourceId, String) -> String? =
            { sourceId, age -> directCgmHeaderSourceLabel(sourceId, age, calibrated) }
        slot
    }
    val link = remember(this) {
        val slot: @Composable (SourceId) -> HeaderSourceLink? =
            { sourceId -> directCgmHeaderSourceLink(sourceId, ::open) }
        slot
    }
    CompositionLocalProvider(LocalHeaderSourceLabel provides label, LocalHeaderSourceLink provides link) {
        content()
    }
}
