package com.ddiary.cgmdirect

/** Inputs of [BleSessionMachine]; the GATT adapter (T11.34) translates radio callbacks into these. */
sealed interface BleEvent {
    /** [connectionIndex] is the next unused index; unlock buffers exist for indexes below [unlockLimit]. */
    data class Start(val connectionIndex: Int, val unlockLimit: Int) : BleEvent

    data object Stop : BleEvent

    data object Connected : BleEvent

    data object ServicesDiscovered : BleEvent

    data class LoginWritten(val success: Boolean) : BleEvent

    data class NotificationsEnabled(val success: Boolean) : BleEvent

    class FragmentReceived(val bytes: ByteArray) : BleEvent

    data object Disconnected : BleEvent

    data class TimerFired(val timer: BleTimer) : BleEvent

    data class UnlockRefreshed(val unlockLimit: Int) : BleEvent
}
