package com.ddiary.app.store

import androidx.lifecycle.ViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Store shell navigation state: survives rotation through the ViewModel, while process death
 * reopens the app on Home (docs/specs/ui/0013-home-and-app-shell.md section 5).
 */
internal class ShellViewModel : ViewModel() {
    private val mutableDestination = MutableStateFlow(ShellDestination.HOME)
    val destination: StateFlow<ShellDestination> = mutableDestination.asStateFlow()

    fun onDestinationSelected(destination: ShellDestination) {
        mutableDestination.value = destination
    }

    /** Returns false on Home so the activity handles back and exits. */
    fun onBack(): Boolean {
        if (mutableDestination.value == ShellDestination.HOME) return false
        mutableDestination.value = ShellDestination.HOME
        return true
    }
}
