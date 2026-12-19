package com.ddiary.ui.screen.settings

import com.ddiary.domain.insulin.AirShotWindow

/** Callbacks of the NFC pens section and the air-shot window control. */
data class NfcPensActions(
    val onPenClick: (String) -> Unit = {},
    val onDialogDismiss: () -> Unit = {},
    val onChangeInsulinClick: () -> Unit = {},
    val onInsulinChosen: (String) -> Unit = {},
    val onInsulinSave: () -> Unit = {},
    val onForgetClick: () -> Unit = {},
    val onForgetConfirm: () -> Unit = {},
    val onOpenNfcSettings: () -> Unit = {},
    val onAirShotWindowSelected: (AirShotWindow) -> Unit = {},
)
