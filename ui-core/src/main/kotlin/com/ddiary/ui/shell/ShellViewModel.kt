package com.ddiary.ui.shell

import androidx.lifecycle.ViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Shell navigation state: survives rotation through the ViewModel, while process death reopens the
 * app on Home (docs/specs/ui/0013-home-and-app-shell.md section 5).
 */
class ShellViewModel : ViewModel() {
    private val mutableDestination = MutableStateFlow(ShellDestination.HOME)
    val destination: StateFlow<ShellDestination> = mutableDestination.asStateFlow()

    fun onDestinationSelected(destination: ShellDestination) {
        mutableDestination.value = destination
    }

    fun onBackToHome() {
        mutableDestination.value = ShellDestination.HOME
    }
}
