package com.ddiary.ui.full.cgm

import kotlinx.coroutines.flow.Flow

/** What the sensor screen needs from the Direct CGM stack; the live adapter is T11.23, tests use a fake. */
interface DirectCgmSensorPort {
    val model: Flow<DirectCgmModel>

    /** Waits for an NFC tag, calls [onTagRead] once one is read, then runs the OOP2 round trip and the history fill. */
    suspend fun scan(onTagRead: () -> Unit): ScanOutcome

    /** The only call that enables streaming for [serial]; the screen makes it only after the takeover dialog. */
    suspend fun takeOver(serial: String): ScanOutcome

    suspend fun release()

    /** The explicit "Trust new signature" confirmation. */
    suspend fun trustNewOop2Signature()
}
