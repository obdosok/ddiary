package com.ddiary.cgmdirect

internal enum class BlePhase {
    Idle, AwaitingUnlock, BackingOff, ConnectingDirect, WaitingAuto, Connected, LoggingIn,
    EnablingNotifications, Streaming, Disconnecting,
    ;

    /** True while a GATT client may exist, so a disconnect callback is meaningful. */
    val isLinkPhase: Boolean
        get() = this != Idle && this != AwaitingUnlock && this != BackingOff
}
