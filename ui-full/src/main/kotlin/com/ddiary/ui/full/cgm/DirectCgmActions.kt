package com.ddiary.ui.full.cgm

data class DirectCgmActions(
    val onScanAgain: () -> Unit = {},
    val onNewSensor: () -> Unit = {},
    val onReleaseClick: () -> Unit = {},
    val onReleaseConfirm: () -> Unit = {},
    val onTakeOverConfirm: () -> Unit = {},
    val onReviewOop2: () -> Unit = {},
    val onTrustOop2: () -> Unit = {},
    val onDismissDialog: () -> Unit = {},
    val onAllowBluetooth: () -> Unit = {},
    val onOpenOop2Help: () -> Unit = {},
)
