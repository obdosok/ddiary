package com.ddiary.ui.full.cgm

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ddiary.ui.full.R

/** Binds the state holder to the screen and shows the "+%n history points" snackbar. */
@Composable
fun directCgmSensorRoute(
    viewModel: DirectCgmSensorViewModel,
    snackbarHostState: SnackbarHostState,
    links: DirectCgmLinks,
    modifier: Modifier = Modifier,
    belowSensorCard: (@Composable () -> Unit)? = null,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val resources = LocalContext.current.resources
    LaunchedEffect(viewModel, resources) {
        viewModel.effects.collect { effect ->
            snackbarHostState.showSnackbar(
                resources.getString(R.string.cgm_direct_backfill_done, effect.historyPoints),
            )
        }
    }
    val actions = remember(viewModel, links) {
        DirectCgmActions(
            onScanAgain = viewModel::onScanAgain,
            onNewSensor = viewModel::onScanAgain,
            onReleaseClick = viewModel::onReleaseClick,
            onReleaseConfirm = viewModel::onReleaseConfirm,
            onTakeOverConfirm = viewModel::onTakeOverConfirm,
            onReviewOop2 = viewModel::onReviewOop2,
            onTrustOop2 = viewModel::onTrustOop2,
            onDismissDialog = viewModel::onDialogDismissed,
            onAllowBluetooth = links.onAllowBluetooth,
            onOpenOop2Help = links.onOpenOop2Help,
        )
    }
    directCgmSensorScreen(state = state, actions = actions, modifier = modifier, belowSensorCard = belowSensorCard)
}
