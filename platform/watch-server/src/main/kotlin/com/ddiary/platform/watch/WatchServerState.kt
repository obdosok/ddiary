package com.ddiary.platform.watch

/** What Settings shows on the Watch server state line (UI spec 0015 section 2). */
sealed interface WatchServerState {
    data object Off : WatchServerState

    data class Listening(val port: Int) : WatchServerState

    data class Busy(val port: Int) : WatchServerState
}
