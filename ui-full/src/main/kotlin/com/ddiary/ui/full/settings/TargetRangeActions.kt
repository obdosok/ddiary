package com.ddiary.ui.full.settings

/** Callbacks the target-range Settings section forwards to its state holder (UI spec 0014). */
data class TargetRangeActions(
    val onOpen: () -> Unit = {},
    val onLowChanged: (String) -> Unit = {},
    val onHighChanged: (String) -> Unit = {},
    val onReset: () -> Unit = {},
    val onCancel: () -> Unit = {},
    val onSave: () -> Unit = {},
)
