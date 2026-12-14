package com.ddiary.app.store

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ShellViewModelTest {
    @Test
    fun startsOnHome() {
        val viewModel = ShellViewModel()

        assertEquals(ShellDestination.HOME, viewModel.destination.value)
    }

    @Test
    fun selectsHistoryAndSettings() {
        val viewModel = ShellViewModel()

        viewModel.onDestinationSelected(ShellDestination.HISTORY)
        assertEquals(ShellDestination.HISTORY, viewModel.destination.value)

        viewModel.onDestinationSelected(ShellDestination.SETTINGS)
        assertEquals(ShellDestination.SETTINGS, viewModel.destination.value)
    }

    @Test
    fun backFromHistoryReturnsToHome() {
        val viewModel = ShellViewModel()
        viewModel.onDestinationSelected(ShellDestination.HISTORY)

        assertTrue(viewModel.onBack())
        assertEquals(ShellDestination.HOME, viewModel.destination.value)
    }

    @Test
    fun backFromSettingsReturnsToHome() {
        val viewModel = ShellViewModel()
        viewModel.onDestinationSelected(ShellDestination.SETTINGS)

        assertTrue(viewModel.onBack())
        assertEquals(ShellDestination.HOME, viewModel.destination.value)
    }

    @Test
    fun backOnHomeIsNotConsumed() {
        val viewModel = ShellViewModel()

        assertFalse(viewModel.onBack())
        assertEquals(ShellDestination.HOME, viewModel.destination.value)
    }
}
