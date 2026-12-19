package com.ddiary.ui.screen.settings

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.onStart

/** Behaviour of the Watch server row; [updates] re-reads the port whenever a choice or the server state changes. */
class WatchServerSettingsController(private val system: WatchServerSystem) {
    private val changes = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    val updates: Flow<WatchServerSetting> = merge(changes, system.observeStatus().map { })
        .onStart { emit(Unit) }
        .map { system.read() }

    fun onEnabledChange(enabled: Boolean) {
        system.setEnabled(enabled)
        changes.tryEmit(Unit)
    }

    fun onPortChange(port: Int) {
        system.setPort(port)
        changes.tryEmit(Unit)
    }
}
