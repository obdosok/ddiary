package com.ddiary.ui.screen.manualglucose

/** List area state; [Loading] lasts until the first observation emission (docs/specs/ui/0001-manual-glucose.md). */
sealed interface ManualGlucoseListState {
    data object Loading : ManualGlucoseListState

    data class Loaded(val rows: List<ManualGlucoseRow>) : ManualGlucoseListState

    data object Error : ManualGlucoseListState
}
