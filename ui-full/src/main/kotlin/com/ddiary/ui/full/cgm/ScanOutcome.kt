package com.ddiary.ui.full.cgm

sealed interface ScanOutcome {
    data class Done(val historyPoints: Int) : ScanOutcome

    /** The tag was read but its serial is not confirmed; streaming stays off until [DirectCgmSensorPort.takeOver]. */
    data class NeedsTakeover(val serial: String) : ScanOutcome

    data class Failed(val error: DirectCgmError) : ScanOutcome
}
