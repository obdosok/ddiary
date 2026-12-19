package com.ddiary.ui.full.cgm

/** Dialog visibility is state (ui-core AGENTS section 2); the takeover dialog carries its serial. */
sealed interface DirectCgmDialog {
    data class TakeOver(val serial: String) : DirectCgmDialog

    data object Release : DirectCgmDialog

    data object Oop2SignatureChanged : DirectCgmDialog
}
