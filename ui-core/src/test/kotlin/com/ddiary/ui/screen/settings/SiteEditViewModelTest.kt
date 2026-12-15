package com.ddiary.ui.screen.settings

import androidx.lifecycle.SavedStateHandle
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

@OptIn(ExperimentalCoroutinesApi::class)
class SiteEditViewModelTest {
    @Test
    fun addSuccessSavesSiteAndReturnsToSites() = runSiteEditTest { harness, effects ->
        val viewModel = harness.viewModel()
        viewModel.onOpened(null)
        viewModel.onNameChanged("Abdomen, lipodystrophy zone")
        viewModel.onSaveClicked()
        advanceUntilIdle()

        val saved = harness.sites.inserted.single()
        assertEquals("Abdomen, lipodystrophy zone", saved.name)
        assertFalse(saved.isHidden)
        assertEquals(listOf<SiteEditViewModel.Effect>(SiteEditViewModel.Effect.ReturnToSites), effects)
        assertFalse(viewModel.state.value.isSaving)
    }

    @Test
    fun renameSuccessUpdatesTheSiteAndReturnsToSites() = runSiteEditTest { harness, effects ->
        val viewModel = harness.viewModel()
        viewModel.onOpened("site-1")
        advanceUntilIdle()
        assertEquals("Lipodystrophy zone", viewModel.state.value.name)

        viewModel.onNameChanged("Left thigh zone")
        viewModel.onSaveClicked()
        advanceUntilIdle()

        assertEquals("Left thigh zone", harness.sites.sites.value.single().name)
        assertEquals(listOf("site-1" to "Left thigh zone"), harness.sites.renamed)
        assertEquals(listOf<SiteEditViewModel.Effect>(SiteEditViewModel.Effect.ReturnToSites), effects)
    }

    @Test
    fun requiredNameShowsAnInlineErrorAndStays() = runSiteEditTest { harness, effects ->
        val viewModel = harness.viewModel()
        viewModel.onOpened(null)
        viewModel.onSaveClicked()
        advanceUntilIdle()

        assertEquals(SiteEditUiState.NameError.REQUIRED, viewModel.state.value.nameError)
        assertTrue(effects.isEmpty())
        assertFalse(viewModel.state.value.isSaving)
    }

    @Test
    fun tooLongNameShowsAnInlineError() = runSiteEditTest { harness, effects ->
        val viewModel = harness.viewModel()
        viewModel.onOpened(null)
        viewModel.onNameChanged("a".repeat(41))
        viewModel.onSaveClicked()
        advanceUntilIdle()

        assertEquals(SiteEditUiState.NameError.TOO_LONG, viewModel.state.value.nameError)
        assertTrue(effects.isEmpty())
    }

    @Test
    fun takenNameShowsAnInlineErrorIgnoringCase() = runSiteEditTest { harness, effects ->
        val viewModel = harness.viewModel()
        viewModel.onOpened(null)
        viewModel.onNameChanged("lipodystrophy zone")
        viewModel.onSaveClicked()
        advanceUntilIdle()

        assertEquals(SiteEditUiState.NameError.TAKEN, viewModel.state.value.nameError)
        assertTrue(effects.isEmpty())
    }

    @Test
    fun hideMarksTheSiteHiddenAndReturnsToSites() = runSiteEditTest { harness, effects ->
        val viewModel = harness.viewModel()
        viewModel.onOpened("site-1")
        advanceUntilIdle()

        viewModel.onHideAction(SiteEditViewModel.HideAction.OPEN)
        assertTrue(viewModel.state.value.hideDialogVisible)
        viewModel.onHideAction(SiteEditViewModel.HideAction.CONFIRM)
        advanceUntilIdle()

        assertTrue(harness.sites.sites.value.single().isHidden)
        assertEquals(listOf<SiteEditViewModel.Effect>(SiteEditViewModel.Effect.ReturnToSites), effects)
    }

    @Test
    fun notCustomShowsTheSaveErrorAndKeepsTheValues() = runSiteEditTest { harness, effects ->
        val viewModel = harness.viewModel()
        viewModel.onOpened("site-1")
        advanceUntilIdle()
        viewModel.onNameChanged("Renamed")
        harness.sites.sites.value = emptyList()

        viewModel.onSaveClicked()
        advanceUntilIdle()

        val state = viewModel.state.value
        assertTrue(state.saveErrorVisible)
        assertEquals("Renamed", state.name)
        assertFalse(state.isSaving)
        assertTrue(effects.isEmpty())
    }

    @Test
    fun storageFailureKeepsValuesAndShowsTheSaveError() = runSiteEditTest { harness, effects ->
        harness.sites.writeFailure = IllegalStateException("disk full")
        val viewModel = harness.viewModel()
        viewModel.onOpened(null)
        viewModel.onNameChanged("Zone A")
        viewModel.onSaveClicked()
        advanceUntilIdle()

        val state = viewModel.state.value
        assertTrue(state.saveErrorVisible)
        assertEquals("Zone A", state.name)
        assertFalse(state.isSaving)
        assertTrue(effects.isEmpty())
    }

    @Test
    fun hideFailureKeepsValuesAndShowsTheSaveError() = runSiteEditTest { harness, effects ->
        val viewModel = harness.viewModel()
        viewModel.onOpened("site-1")
        advanceUntilIdle()
        harness.sites.writeFailure = IllegalStateException("disk full")

        viewModel.onHideAction(SiteEditViewModel.HideAction.OPEN)
        viewModel.onHideAction(SiteEditViewModel.HideAction.CONFIRM)
        advanceUntilIdle()

        val state = viewModel.state.value
        assertTrue(state.saveErrorVisible)
        assertEquals("Lipodystrophy zone", state.name)
        assertFalse(state.hideDialogVisible)
        assertFalse(state.isSaving)
        assertTrue(effects.isEmpty())
    }

    @Test
    fun inputDuringLoadingIsIgnoredAndLoadedValuesAreShown() = runSiteEditTest { harness, effects ->
        harness.sites.delayObservations()
        val viewModel = harness.viewModel()
        viewModel.onOpened("site-1")
        assertTrue(viewModel.state.value.isLoading)

        viewModel.onNameChanged("Typed early")
        viewModel.onSaveClicked()
        viewModel.onHideAction(SiteEditViewModel.HideAction.OPEN)
        advanceUntilIdle()

        val loading = viewModel.state.value
        assertTrue(loading.isLoading)
        assertEquals("", loading.name)
        assertFalse(loading.isSaving)
        assertFalse(loading.hideDialogVisible)
        assertTrue(effects.isEmpty())

        harness.sites.releaseObservations()
        advanceUntilIdle()

        val loaded = viewModel.state.value
        assertFalse(loaded.isLoading)
        assertEquals("Lipodystrophy zone", loaded.name)
        assertTrue(effects.isEmpty())
    }

    @Test
    fun closingDuringLoadingCancelsTheLoadAndLeavesNoLateUpdate() = runSiteEditTest { harness, effects ->
        harness.sites.delayObservations()
        val viewModel = harness.viewModel()
        viewModel.onOpened("site-1")
        viewModel.onBackRequested()
        advanceUntilIdle()

        assertFalse(viewModel.state.value.discardDialogVisible)
        assertEquals(listOf<SiteEditViewModel.Effect>(SiteEditViewModel.Effect.ReturnToSites), effects)

        harness.sites.releaseObservations()
        advanceUntilIdle()

        assertEquals("", viewModel.state.value.name)
        assertFalse(viewModel.state.value.isLoading)
        assertEquals(listOf<SiteEditViewModel.Effect>(SiteEditViewModel.Effect.ReturnToSites), effects)
    }

    @Test
    fun unknownOrBuiltInIdReturnsToSites() = runSiteEditTest { harness, effects ->
        val viewModel = harness.viewModel()
        viewModel.onOpened("abdomen")
        advanceUntilIdle()

        assertFalse(viewModel.state.value.isLoading)
        assertEquals(listOf<SiteEditViewModel.Effect>(SiteEditViewModel.Effect.ReturnToSites), effects)

        effects.clear()
        viewModel.onOpened("missing-site")
        advanceUntilIdle()

        assertFalse(viewModel.state.value.isLoading)
        assertEquals(listOf<SiteEditViewModel.Effect>(SiteEditViewModel.Effect.ReturnToSites), effects)
    }

    @Test
    fun cleanAddLeavesWithoutADiscardDialog() = runSiteEditTest { harness, effects ->
        val viewModel = harness.viewModel()
        viewModel.onOpened(null)
        viewModel.onBackRequested()
        advanceUntilIdle()

        assertFalse(viewModel.state.value.discardDialogVisible)
        assertEquals(listOf<SiteEditViewModel.Effect>(SiteEditViewModel.Effect.ReturnToSites), effects)
    }

    @Test
    fun dirtyAddAsksBeforeDiscardingAndKeepsEditingOnDismiss() = runSiteEditTest { harness, effects ->
        val viewModel = harness.viewModel()
        viewModel.onOpened(null)
        viewModel.onNameChanged("Draft")
        viewModel.onBackRequested()
        advanceUntilIdle()

        assertTrue(viewModel.state.value.discardDialogVisible)
        assertTrue(effects.isEmpty())

        viewModel.onDiscardAnswered(false)
        assertFalse(viewModel.state.value.discardDialogVisible)
        assertEquals("Draft", viewModel.state.value.name)

        viewModel.onBackRequested()
        viewModel.onDiscardAnswered(true)
        advanceUntilIdle()

        assertFalse(viewModel.state.value.discardDialogVisible)
        assertEquals(listOf<SiteEditViewModel.Effect>(SiteEditViewModel.Effect.ReturnToSites), effects)
    }

    @Test
    fun renameIsDirtyAgainstTheOpenedSite() = runSiteEditTest { harness, effects ->
        val viewModel = harness.viewModel()
        viewModel.onOpened("site-1")
        advanceUntilIdle()

        viewModel.onBackRequested()
        advanceUntilIdle()
        assertEquals(listOf<SiteEditViewModel.Effect>(SiteEditViewModel.Effect.ReturnToSites), effects)

        effects.clear()
        val dirtyViewModel = harness.viewModel()
        dirtyViewModel.onOpened("site-1")
        advanceUntilIdle()
        dirtyViewModel.onNameChanged("Changed")
        dirtyViewModel.onBackRequested()
        advanceUntilIdle()

        assertTrue(dirtyViewModel.state.value.discardDialogVisible)
        assertTrue(effects.isEmpty())
    }

    @Test
    fun valuesAndOpenDialogSurviveRecreation() = runSiteEditTest { harness, _ ->
        val handle = SavedStateHandle()
        val first = harness.viewModel(handle)
        first.onOpened("site-1")
        advanceUntilIdle()
        first.onNameChanged("Renamed")
        first.onHideAction(SiteEditViewModel.HideAction.OPEN)

        val restoredHandle = SavedStateHandle(
            handle.keys().associateWith { key -> handle.get<Any?>(key) },
        )
        val restored = harness.viewModel(restoredHandle)
        restored.onOpened("site-1")
        advanceUntilIdle()

        val state = restored.state.value
        assertEquals("Renamed", state.name)
        assertTrue(state.hideDialogVisible)
        assertNull(state.nameError)
    }

    private fun runSiteEditTest(
        block: suspend TestScope.(
            harness: SiteEditHarness,
            effects: MutableList<SiteEditViewModel.Effect>,
        ) -> Unit,
    ) = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        try {
            val harness = SiteEditHarness()
            val effects = mutableListOf<SiteEditViewModel.Effect>()
            harness.onViewModelCreated = { viewModel ->
                backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
                    viewModel.effects.collect { effects += it }
                }
            }
            block(harness, effects)
        } finally {
            Dispatchers.resetMain()
        }
    }
}
