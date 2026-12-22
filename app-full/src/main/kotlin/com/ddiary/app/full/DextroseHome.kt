package com.ddiary.app.full

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ddiary.ui.full.dextrose.DextroseRowActions
import com.ddiary.ui.full.dextrose.DextroseRowUi
import com.ddiary.ui.full.dextrose.dextroseRow
import com.ddiary.ui.full.dextrose.dextroseSettingsRow
import com.ddiary.ui.full.dextrose.dextroseWeightDialog
import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope

/** The content of the Home reminder extras slot: the dextrose row, drawn only while the controller says so. */
internal fun dextroseHomeContent(wiring: DextroseWiring): @Composable () -> Unit =
    { dextroseHomeRow(wiring.controller) }

@Composable
private fun dextroseHomeRow(controller: DextroseRowController) {
    val state by controller.state.collectAsStateWithLifecycle()
    if (!state.visible && !state.weightDialog) return
    val actions = remember(controller) { DextroseRowActions(controller::onAddClick, controller::onUndoClick) }
    Box {
        if (state.visible) {
            dextroseRow(
                ui = DextroseRowUi(state.tabletGrams, state.count, state.lastTapMs, state.storageError),
                actions = actions,
            )
        }
        if (state.weightDialog) {
            dextroseWeightDialog(
                currentGrams = null,
                onSave = controller::onWeightSaved,
                onDismiss = controller::onWeightDismissed,
            )
        }
    }
}

/** The "Dextrose tablet" row of Settings, "Food and AI", with its weight dialog; a save here logs nothing. */
@Composable
internal fun dextroseSettingsContent(wiring: DextroseWiring) {
    val grams by remember(wiring) { wiring.store.observeDextroseTabletGrams() }
        .collectAsStateWithLifecycle(initialValue = null)
    var editing by rememberSaveable { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    dextroseSettingsRow(grams = grams, onClick = { editing = true })
    if (editing) {
        dextroseWeightDialog(
            currentGrams = grams,
            onSave = { value ->
                scope.launch { wiring.store.saveDextroseTabletGrams(value) }
                editing = false
            },
            onDismiss = { editing = false },
        )
    }
}
