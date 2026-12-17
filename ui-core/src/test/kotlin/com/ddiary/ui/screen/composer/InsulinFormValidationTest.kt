package com.ddiary.ui.screen.composer

import com.ddiary.domain.SourceId
import com.ddiary.domain.insulin.InjectionSide
import com.ddiary.domain.insulin.InjectionSite
import com.ddiary.domain.insulin.InsulinCategory
import com.ddiary.ui.screen.manualglucose.FakeClock
import com.ddiary.ui.screen.manualglucose.FakeIdGenerator
import java.time.LocalTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent

class InsulinFormValidationTest {
    @Test
    fun opensOnTheFirstBuiltInInsulinWhenNothingWasUsedBefore() = runInsulinFormTest {
        val viewModel = createComposerViewModel()
        viewModel.onOpened()
        viewModel.onTabSelected(ComposerTab.INSULIN)
        advanceUntilIdle()

        val state = viewModel.state.value
        assertEquals(ComposerTab.INSULIN, state.selectedTab)
        assertEquals(InsulinCategory.BOLUS, state.insulin.category)
        assertEquals(FIASP, state.insulin.insulinId)
        assertEquals("", state.insulin.doseText)
        assertNull(state.insulin.site)
        assertNull(state.insulin.side)
        assertNull(state.insulin.validationError)
        assertEquals(listOf(FIASP, HUMALOG), state.insulin.insulinsOfCategory.map { it.id })
    }

    @Test
    fun switchingTheTypePicksThatTypesFirstBuiltInAndFiltersThePicker() = runInsulinFormTest {
        val viewModel = createComposerViewModel()
        viewModel.onOpened()
        advanceUntilIdle()

        viewModel.insulinForm.onCategorySelected(InsulinCategory.BASAL)
        advanceUntilIdle()
        assertEquals(LANTUS, viewModel.state.value.insulin.insulinId)
        assertEquals(listOf(LANTUS), viewModel.state.value.insulin.insulinsOfCategory.map { it.id })

        viewModel.insulinForm.onCategorySelected(InsulinCategory.BOLUS)
        advanceUntilIdle()
        assertEquals(FIASP, viewModel.state.value.insulin.insulinId)
    }

    @Test
    fun opensOnTheMostRecentlyUsedInsulinOfTheType() = runInsulinFormTest {
        val repository = FakeInsulinRepository()
        repository.latestByCategory[InsulinCategory.BOLUS] = HUMALOG
        val viewModel = createComposerViewModel(insulin = InsulinFakes(repository = repository))
        viewModel.onOpened()
        advanceUntilIdle()

        assertEquals(HUMALOG, viewModel.state.value.insulin.insulinId)
        assertEquals(listOf(FIASP, HUMALOG), viewModel.state.value.insulin.insulinsOfCategory.map { it.id })
    }

    @Test
    fun switchingTheTypeUsesThatTypesMostRecentlyUsedInsulin() = runInsulinFormTest {
        val repository = FakeInsulinRepository()
        repository.latestByCategory[InsulinCategory.BOLUS] = HUMALOG
        repository.latestByCategory[InsulinCategory.BASAL] = LANTUS
        val viewModel = createComposerViewModel(insulin = InsulinFakes(repository = repository))
        viewModel.onOpened()
        advanceUntilIdle()
        assertEquals(HUMALOG, viewModel.state.value.insulin.insulinId)

        viewModel.insulinForm.onCategorySelected(InsulinCategory.BASAL)
        advanceUntilIdle()

        assertEquals(LANTUS, viewModel.state.value.insulin.insulinId)
    }

    @Test
    fun anInvalidDoseStaysInlineWithoutCallingTheService() = runInsulinFormTest {
        val cases = listOf(
            "" to InsulinValidationError.REQUIRED,
            "abc" to InsulinValidationError.NOT_A_NUMBER,
            "0" to InsulinValidationError.NOT_POSITIVE,
            "-2,5" to InsulinValidationError.NOT_POSITIVE,
        )
        for ((text, expected) in cases) {
            val repository = FakeInsulinRepository()
            val idGenerator = FakeIdGenerator()
            val viewModel = createComposerViewModel(
                insulin = InsulinFakes(repository = repository),
                idGenerator = idGenerator,
            )
            viewModel.onOpened()
            advanceUntilIdle()
            viewModel.insulinForm.onDoseChanged(text)
            viewModel.insulinForm.onSaveClicked()
            advanceUntilIdle()
            assertEquals(expected, viewModel.state.value.insulin.validationError, "input '$text'")
            assertTrue(repository.saved.isEmpty(), "input '$text'")
            assertTrue(idGenerator.issued.isEmpty(), "input '$text'")
        }
    }

    @Test
    fun anEmptyCatalogAsksForAnInsulin() = runInsulinFormTest {
        val repository = FakeInsulinRepository()
        val viewModel = createComposerViewModel(
            insulin = InsulinFakes(
                repository = repository,
                catalog = FakeInsulinCatalogRepository(emptyList()),
            ),
        )
        viewModel.onOpened()
        advanceUntilIdle()

        viewModel.insulinForm.onDoseChanged("4")
        viewModel.insulinForm.onSaveClicked()
        advanceUntilIdle()
        assertEquals(InsulinValidationError.CHOOSE_INSULIN, viewModel.state.value.insulin.validationError)
        assertTrue(repository.saved.isEmpty())
    }

    @Test
    fun theCatalogArrivingAfterAChooseInsulinErrorClearsIt() = runInsulinFormTest {
        val repository = FakeInsulinRepository()
        val catalog = FakeInsulinCatalogRepository(emptyList())
        val viewModel = createComposerViewModel(
            insulin = InsulinFakes(repository = repository, catalog = catalog),
        )
        viewModel.onOpened()
        advanceUntilIdle()

        viewModel.insulinForm.onDoseChanged("4")
        viewModel.insulinForm.onSaveClicked()
        advanceUntilIdle()
        assertEquals(InsulinValidationError.CHOOSE_INSULIN, viewModel.state.value.insulin.validationError)

        catalog.emit(insulinCatalog())
        advanceUntilIdle()

        val state = viewModel.state.value.insulin
        assertNull(state.validationError)
        assertEquals(FIASP, state.insulinId)
        assertEquals("4", state.doseText)
        assertTrue(repository.saved.isEmpty())
    }

    @Test
    fun siteAndSideAreOptionalAndASideRequiresASite() = runInsulinFormTest {
        val viewModel = createComposerViewModel()
        viewModel.onOpened()
        advanceUntilIdle()

        viewModel.insulinForm.onSideClicked(InjectionSide.LEFT)
        assertNull(viewModel.state.value.insulin.side)

        viewModel.insulinForm.onSiteSelected(InjectionSite.ABDOMEN)
        viewModel.insulinForm.onSideClicked(InjectionSide.LEFT)
        assertEquals(InjectionSide.LEFT, viewModel.state.value.insulin.side)

        viewModel.insulinForm.onSideClicked(InjectionSide.LEFT)
        assertNull(viewModel.state.value.insulin.side)

        viewModel.insulinForm.onSideClicked(InjectionSide.RIGHT)
        viewModel.insulinForm.onSiteSelected(InjectionSite.THIGH)
        assertEquals(InjectionSide.RIGHT, viewModel.state.value.insulin.side)

        viewModel.insulinForm.onSiteSelected(null)
        assertNull(viewModel.state.value.insulin.side)
    }

    @Test
    fun savesABolusWithSiteAndSideAndClosesTheSheet() = runInsulinFormTest {
        val clock = FakeClock(epochMs(2026, 12, 14, 12, 0))
        val repository = FakeInsulinRepository()
        val viewModel = createComposerViewModel(clock = clock, insulin = InsulinFakes(repository = repository))
        viewModel.onOpened()
        advanceUntilIdle()

        viewModel.insulinForm.onDoseChanged("4,5")
        viewModel.insulinForm.onSiteSelected(InjectionSite.ABDOMEN)
        viewModel.insulinForm.onSideClicked(InjectionSide.LEFT)
        viewModel.insulinForm.onSaveClicked()
        advanceUntilIdle()

        val saved = repository.saved.single()
        assertEquals(4.5, saved.dose.units)
        assertEquals(InsulinCategory.BOLUS, saved.category)
        assertEquals(InjectionSite.ABDOMEN, saved.injectionSite)
        assertEquals(InjectionSide.LEFT, saved.injectionSide)
        assertEquals(SourceId.MANUAL, saved.source)
        assertFalse(saved.isAirShot)
        assertEquals(clock.epochMs, saved.eventTime.utcEpochMs)
        assertFalse(viewModel.state.value.isOpen)
        assertFalse(viewModel.state.value.insulin.isSaving)
    }

    @Test
    fun aPickedFutureTimeIsSavedAsNow() = runInsulinFormTest {
        val clock = FakeClock(epochMs(2026, 12, 14, 12, 0))
        val repository = FakeInsulinRepository()
        val viewModel = createComposerViewModel(clock = clock, insulin = InsulinFakes(repository = repository))
        viewModel.onOpened()
        advanceUntilIdle()

        viewModel.timeChip.onTimeSelected(LocalTime.of(23, 0))
        assertTrue(viewModel.state.value.time.futureClamped)
        viewModel.insulinForm.onDoseChanged("2")
        viewModel.insulinForm.onSaveClicked()
        advanceUntilIdle()

        assertEquals(clock.epochMs, repository.saved.single().eventTime.utcEpochMs)
    }

    @Test
    fun theUnsavedDoseMakesTheSheetDirty() = runInsulinFormTest {
        val viewModel = createComposerViewModel()
        viewModel.onOpened()
        advanceUntilIdle()

        viewModel.insulinForm.onDoseChanged("4")
        assertTrue(viewModel.onDismissRequested())
        assertTrue(viewModel.state.value.discardDialogVisible)
    }

    @Test
    fun changingTheTypeMakesTheSheetDirty() = runInsulinFormTest {
        val viewModel = createComposerViewModel()
        viewModel.onOpened()
        advanceUntilIdle()

        viewModel.insulinForm.onCategorySelected(InsulinCategory.BASAL)

        assertTrue(viewModel.onDismissRequested())
        assertTrue(viewModel.state.value.discardDialogVisible)
        assertTrue(viewModel.state.value.isOpen)
    }

    @Test
    fun changingOnlyTheInsulinMakesTheSheetDirty() = runInsulinFormTest {
        val viewModel = createComposerViewModel()
        viewModel.onOpened()
        advanceUntilIdle()

        viewModel.insulinForm.onInsulinSelected(HUMALOG)

        assertTrue(viewModel.onDismissRequested())
        assertTrue(viewModel.state.value.discardDialogVisible)
        assertTrue(viewModel.state.value.isOpen)
    }

    @Test
    fun switchingTypeBeforeTheOpeningDefaultLoadsDoesNotMakeTheFormDirty() = runInsulinFormTest {
        val repository = FakeInsulinRepository()
        val gate = CompletableDeferred<Unit>()
        repository.latestGate = gate
        val viewModel = createComposerViewModel(insulin = InsulinFakes(repository = repository))
        viewModel.onOpened()
        runCurrent()

        viewModel.insulinForm.onCategorySelected(InsulinCategory.BASAL)
        repository.latestGate = null
        gate.complete(Unit)
        advanceUntilIdle()
        assertEquals(LANTUS, viewModel.state.value.insulin.insulinId)

        viewModel.insulinForm.onCategorySelected(InsulinCategory.BOLUS)
        advanceUntilIdle()

        assertEquals(FIASP, viewModel.state.value.insulin.insulinId)
        assertFalse(viewModel.onDismissRequested())
        assertFalse(viewModel.state.value.discardDialogVisible)
    }

    @Test
    fun returningToTheOpeningTypeAndInsulinLeavesNothingToDiscard() = runInsulinFormTest {
        val viewModel = createComposerViewModel()
        viewModel.onOpened()
        advanceUntilIdle()

        viewModel.insulinForm.onCategorySelected(InsulinCategory.BASAL)
        advanceUntilIdle()
        viewModel.insulinForm.onCategorySelected(InsulinCategory.BOLUS)
        advanceUntilIdle()
        viewModel.insulinForm.onInsulinSelected(HUMALOG)
        viewModel.insulinForm.onInsulinSelected(FIASP)

        assertFalse(viewModel.onDismissRequested())
        assertFalse(viewModel.state.value.discardDialogVisible)
    }
}
