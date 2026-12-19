package com.ddiary.ui.screen.settings

import kotlinx.coroutines.flow.Flow

/** Port to the watch server, implemented by each app's wiring (`:ui-core` does not know the server module). */
interface WatchServerSystem {
    fun read(): WatchServerSetting

    /** On starts the watch server, off stops it; the choice persists (spec 8.2, D218). */
    fun setEnabled(enabled: Boolean)

    /** [port] is already within 1024..65535; a running server moves to it. */
    fun setPort(port: Int)

    /** Emits whenever the server changes between off, listening and busy. */
    fun observeStatus(): Flow<WatchServerStatus>
}
