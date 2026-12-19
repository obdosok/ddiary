package com.ddiary.ui.screen.settings

/** The open NFC pens sheet or dialog; pending choices are state (ui-core AGENTS.md section 2). */
sealed interface NfcPenDialog {
    val serial: String

    data class Actions(override val serial: String) : NfcPenDialog

    data class ChangeInsulin(override val serial: String, val chosenInsulinId: String) : NfcPenDialog

    data class ForgetConfirm(override val serial: String) : NfcPenDialog
}
