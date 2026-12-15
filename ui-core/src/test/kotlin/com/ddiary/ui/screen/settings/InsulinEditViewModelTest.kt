package com.ddiary.ui.screen.settings

import androidx.lifecycle.SavedStateHandle
import com.ddiary.domain.insulin.InsulinCategory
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
class InsulinEditViewModelTest {
    @Test
    fun addSuccessSavesEntryAndReturnsToTheCatalog() = runEditTest { harness, effects ->
        val viewModel = harness.viewModel()
        viewModel.onOpened(null)
        viewModel.onNameChanged("My Bolus")
        viewModel.onCategorySelected(InsulinCategory.BOLUS)
        viewModel.onOnsetChanged("~10 min")
        viewModel.onPeakChanged("1 h")
        viewModel.onDurationChanged("4 h")
        viewModel.onSaveClicked()
        advanceUntilIdle()

        val saved = harness.catalog.entries.value.last()
        assertEquals("My Bolus", saved.name)
        assertEquals(InsulinCategory.BOLUS, saved.category)
        assertEquals("~10 min", saved.onset)
        assertEquals("1 h", saved.peak)
        assertEquals("4 h", saved.totalDuration)
        assertFalse(saved.isBuiltIn)
        assertEquals(listOf<InsulinEditViewModel.Effect>(InsulinEditViewModel.Effect.ReturnToCatalog), effects)
        assertFalse(viewModel.state.value.isSaving)
    }

    @Test
    fun editSuccessUpdatesTheEntryAndReturnsToTheCatalog() = runEditTest { harness, effects ->
        val viewModel = harness.viewModel()
        viewModel.onOpened("custom-bolus")
        advanceUntilIdle()
        assertEquals("Home Bolus", viewModel.state.value.name)
        assertEquals("~5 min", viewModel.state.value.onset)

        viewModel.onNameChanged("Home Bolus 2")
        viewModel.onPeakChanged("45 min")
        viewModel.onSaveClicked()
        advanceUntilIdle()

        val updated = harness.catalog.entries.value.first { it.id == "custom-bolus" }
        assertEquals("Home Bolus 2", updated.name)
        assertEquals("~5 min", updated.onset)
        assertEquals("45 min", updated.peak)
        assertEquals(listOf<InsulinEditViewModel.Effect>(InsulinEditViewModel.Effect.ReturnToCatalog), effects)
    }

    @Test
    fun requiredNameShowsAnInlineErrorAndStays() = runEditTest { harness, effects ->
        val viewModel = harness.viewModel()
        viewModel.onOpened(null)
        viewModel.onCategorySelected(InsulinCategory.BOLUS)
        viewModel.onSaveClicked()
        advanceUntilIdle()

        assertEquals(InsulinEditUiState.NameError.REQUIRED, viewModel.state.value.nameError)
        assertTrue(effects.isEmpty())
        assertFalse(viewModel.state.value.isSaving)
    }

    @Test
    fun tooLongNameShowsAnInlineError() = runEditTest { harness, effects ->
        val viewModel = harness.viewModel()
        viewModel.onOpened(null)
        viewModel.onNameChanged("a".repeat(41))
        viewModel.onCategorySelected(InsulinCategory.BOLUS)
        viewModel.onSaveClicked()
        advanceUntilIdle()

        assertEquals(InsulinEditUiState.NameError.TOO_LONG, viewModel.state.value.nameError)
        assertTrue(effects.isEmpty())
    }

    @Test
    fun takenNameShowsAnInlineErrorIgnoringCase() = runEditTest { harness, effects ->
        val viewModel = harness.viewModel()
        viewModel.onOpened(null)
        viewModel.onNameChanged("fiasp")
        viewModel.onCategorySelected(InsulinCategory.BOLUS)
        viewModel.onSaveClicked()
        advanceUntilIdle()

        assertEquals(InsulinEditUiState.NameError.TAKEN, viewModel.state.value.nameError)
        assertTrue(effects.isEmpty())
    }

    @Test
    fun missingTypeShowsAnInlineError() = runEditTest { harness, effects ->
        val viewModel = harness.viewModel()
        viewModel.onOpened(null)
        viewModel.onNameChanged("My Bolus")
        viewModel.onSaveClicked()
        advanceUntilIdle()

        assertTrue(viewModel.state.value.typeRequired)
        assertTrue(effects.isEmpty())
    }

    @Test
    fun typeLockedShowsAnInlineErrorAndKeepsTheStoredType() = runEditTest { harness, effects ->
        harness.insulin.used += "custom-bolus"
        val viewModel = harness.viewModel()
        viewModel.onOpened("custom-bolus")
        advanceUntilIdle()

        viewModel.onCategorySelected(InsulinCategory.BASAL)
        viewModel.onSaveClicked()
        advanceUntilIdle()

        assertTrue(viewModel.state.value.typeLocked)
        assertEquals(InsulinCategory.BOLUS, viewModel.state.value.category)
        assertEquals(InsulinCategory.BOLUS, harness.catalog.entries.value.first { it.id == "custom-bolus" }.category)
        assertTrue(effects.isEmpty())
    }

    @Test
    fun hideMarksTheEntryHiddenAndReturnsToTheCatalog() = runEditTest { harness, effects ->
        val viewModel = harness.viewModel()
        viewModel.onOpened("custom-bolus")
        advanceUntilIdle()

        viewModel.onHideAction(InsulinEditViewModel.HideAction.OPEN)
        assertTrue(viewModel.state.value.hideDialogVisible)
        viewModel.onHideAction(InsulinEditViewModel.HideAction.CONFIRM)
        advanceUntilIdle()

        assertTrue(harness.catalog.entries.value.first { it.id == "custom-bolus" }.isHidden)
        assertEquals(1, harness.catalog.entries.value.count { it.id == "custom-bolus" })
        assertEquals(listOf<InsulinEditViewModel.Effect>(InsulinEditViewModel.Effect.ReturnToCatalog), effects)
    }

    @Test
    fun inputDuringLoadingIsIgnoredAndLoadedValuesAreShown() = runEditTest { harness, effects ->
        harness.catalog.delayObservations()
        val viewModel = harness.viewModel()
        viewModel.onOpened("custom-bolus")
        assertTrue(viewModel.state.value.isLoading)

        viewModel.onNameChanged("Typed early")
        viewModel.onCategorySelected(InsulinCategory.BASAL)
        viewModel.onOnsetChanged("10 min")
        viewModel.onPeakChanged("1 h")
        viewModel.onDurationChanged("4 h")
        viewModel.onSaveClicked()
        viewModel.onHideAction(InsulinEditViewModel.HideAction.OPEN)
        advanceUntilIdle()

        val loading = viewModel.state.value
        assertTrue(loading.isLoading)
        assertEquals("", loading.name)
        assertNull(loading.category)
        assertEquals("", loading.onset)
        assertFalse(loading.isSaving)
        assertFalse(loading.hideDialogVisible)
        assertTrue(effects.isEmpty())

        harness.catalog.releaseObservations()
        advanceUntilIdle()

        val loaded = viewModel.state.value
        assertFalse(loaded.isLoading)
        assertEquals("Home Bolus", loaded.name)
        assertEquals(InsulinCategory.BOLUS, loaded.category)
        assertEquals("~5 min", loaded.onset)
        assertTrue(effects.isEmpty())
    }

    @Test
    fun closingDuringLoadingCancelsTheLoadAndLeavesNoLateUpdate() = runEditTest { harness, effects ->
        harness.catalog.delayObservations()
        val viewModel = harness.viewModel()
        viewModel.onOpened("custom-bolus")
        viewModel.onBackRequested()
        advanceUntilIdle()

        assertFalse(viewModel.state.value.discardDialogVisible)
        assertEquals(listOf<InsulinEditViewModel.Effect>(InsulinEditViewModel.Effect.ReturnToCatalog), effects)

        harness.catalog.releaseObservations()
        advanceUntilIdle()

        assertEquals("", viewModel.state.value.name)
        assertFalse(viewModel.state.value.isLoading)
        assertEquals(listOf<InsulinEditViewModel.Effect>(InsulinEditViewModel.Effect.ReturnToCatalog), effects)
    }

    @Test
    fun unknownOrBuiltInIdReturnsToTheCatalog() = runEditTest { harness, effects ->
        val viewModel = harness.viewModel()
        viewModel.onOpened("fiasp")
        advanceUntilIdle()

        assertFalse(viewModel.state.value.isLoading)
        assertEquals(listOf<InsulinEditViewModel.Effect>(InsulinEditViewModel.Effect.ReturnToCatalog), effects)

        effects.clear()
        viewModel.onOpened("missing-insulin")
        advanceUntilIdle()

        assertFalse(viewModel.state.value.isLoading)
        assertEquals(listOf<InsulinEditViewModel.Effect>(InsulinEditViewModel.Effect.ReturnToCatalog), effects)
    }

    @Test
    fun storageFailureKeepsValuesAndShowsTheSaveError() = runEditTest { harness, effects ->
        harness.catalog.writeFailure = IllegalStateException("disk full")
        val viewModel = harness.viewModel()
        viewModel.onOpened(null)
        viewModel.onNameChanged("My Bolus")
        viewModel.onCategorySelected(InsulinCategory.BOLUS)
        viewModel.onOnsetChanged("10 min")
        viewModel.onSaveClicked()
        advanceUntilIdle()

        val state = viewModel.state.value
        assertTrue(state.saveErrorVisible)
        assertEquals("My Bolus", state.name)
        assertEquals(InsulinCategory.BOLUS, state.category)
        assertEquals("10 min", state.onset)
        assertTrue(effects.isEmpty())
    }

    @Test
    fun cleanAddLeavesWithoutADiscardDialog() = runEditTest { harness, effects ->
        val viewModel = harness.viewModel()
        viewModel.onOpened(null)
        viewModel.onBackRequested()
        advanceUntilIdle()

        assertFalse(viewModel.state.value.discardDialogVisible)
        assertEquals(listOf<InsulinEditViewModel.Effect>(InsulinEditViewModel.Effect.ReturnToCatalog), effects)
    }

    @Test
    fun dirtyAddAsksBeforeDiscardingAndKeepsEditingOnDismiss() = runEditTest { harness, effects ->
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
        assertEquals(listOf<InsulinEditViewModel.Effect>(InsulinEditViewModel.Effect.ReturnToCatalog), effects)
    }

    @Test
    fun editIsDirtyAgainstTheOpenedEntry() = runEditTest { harness, effects ->
        val viewModel = harness.viewModel()
        viewModel.onOpened("custom-bolus")
        advanceUntilIdle()

        viewModel.onBackRequested()
        advanceUntilIdle()
        assertEquals(listOf<InsulinEditViewModel.Effect>(InsulinEditViewModel.Effect.ReturnToCatalog), effects)

        effects.clear()
        val dirtyViewModel = harness.viewModel()
        dirtyViewModel.onOpened("custom-bolus")
        advanceUntilIdle()
        dirtyViewModel.onDurationChanged("changed")
        dirtyViewModel.onBackRequested()
        advanceUntilIdle()

        assertTrue(dirtyViewModel.state.value.discardDialogVisible)
        assertTrue(effects.isEmpty())
    }

    @Test
    fun valuesAndOpenDialogSurviveRecreation() = runEditTest { harness, _ ->
        val handle = SavedStateHandle()
        val first = harness.viewModel(handle)
        first.onOpened("custom-bolus")
        advanceUntilIdle()
        first.onNameChanged("Renamed")
        first.onOnsetChanged("15 min")
        first.onHideAction(InsulinEditViewModel.HideAction.OPEN)

        val restoredHandle = SavedStateHandle(
            handle.keys().associateWith { key -> handle.get<Any?>(key) },
        )
        val restored = harness.viewModel(restoredHandle)
        restored.onOpened("custom-bolus")
        advanceUntilIdle()

        val state = restored.state.value
        assertEquals("Renamed", state.name)
        assertEquals("15 min", state.onset)
        assertTrue(state.hideDialogVisible)
        assertNull(state.nameError)
    }

    private fun runEditTest(
        block: suspend TestScope.(
            harness: InsulinEditHarness,
            effects: MutableList<InsulinEditViewModel.Effect>,
        ) -> Unit,
    ) = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        try {
            val harness = InsulinEditHarness()
            val effects = mutableListOf<InsulinEditViewModel.Effect>()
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
