package com.ddiary.ui.screen.composer

import com.ddiary.diary.Favourite
import com.ddiary.diary.FavouriteKind
import com.ddiary.diary.MealReading
import com.ddiary.ui.screen.manualglucose.FakeIdGenerator
import com.ddiary.ui.screen.manualglucose.FakeLogger
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent

class MealEditorFavouriteChipTest {
    @Test
    fun theChipPinsTheSavedMealAndTheObservedListFlipsItToInFavourites() = runMealFormTest {
        val fakes = InsulinFakes()
        val viewModel = openedEditor(fakes)
        assertFalse(viewModel.state.value.meal.hasMealFavourite())

        viewModel.mealForm.onMealFavouriteToggled()
        advanceUntilIdle()

        val saved = fakes.favourites.saved.single()
        assertEquals(FavouriteKind.MEAL, saved.kind)
        assertEquals("Porridge", saved.name)
        assertEquals(1.5, saved.portionFactor)
        assertTrue(viewModel.state.value.meal.hasMealFavourite())
    }

    @Test
    fun theChipUnpinsByTheSavedNameWhenTheMealIsAlreadyAFavourite() = runMealFormTest {
        val fakes = InsulinFakes()
        fakes.favourites.seed(Favourite(FavouriteKind.MEAL, "porridge", listOf(oatsComponent()), 1.0, 3L))
        val viewModel = openedEditor(fakes)
        assertTrue(viewModel.state.value.meal.hasMealFavourite())

        viewModel.mealForm.onMealFavouriteToggled()
        advanceUntilIdle()

        assertEquals(listOf(FavouriteKind.MEAL to "Porridge"), fakes.favourites.unpinned)
        assertFalse(viewModel.state.value.meal.hasMealFavourite())
    }

    @Test
    fun aBlankTextUsesTheComponentNamesJoinedLikePinMeal() = runMealFormTest {
        val fakes = InsulinFakes()
        val rice = thirdsComponent().copy(name = "Rice")
        val viewModel = openedEditor(fakes, storedMeal(text = "  ", components = listOf(thirdsComponent(), rice)))

        viewModel.mealForm.onMealFavouriteToggled()
        advanceUntilIdle()

        assertEquals("Oats, Rice", fakes.favourites.saved.single().name)
        assertTrue(viewModel.state.value.meal.hasMealFavourite())
    }

    @Test
    fun theChipNameIsHiddenForAMealWithBlankTextAndNoComponents() {
        val blank = MealFormUiState(openingDescription = " ", openingComponents = emptyList())
        val named = MealFormUiState(openingComponents = listOf(MealComponentDraft(key = 1, nameText = "Oats")))

        assertNull(blank.mealFavouriteName())
        assertFalse(blank.hasMealFavourite())
        assertEquals("Oats", named.mealFavouriteName())
    }

    @Test
    fun theChipDoesNothingOnANewForm() = runMealFormTest {
        val fakes = InsulinFakes()
        val viewModel = createComposerViewModel(insulin = fakes)
        viewModel.onOpened()

        viewModel.mealForm.onMealFavouriteToggled()
        advanceUntilIdle()

        assertTrue(fakes.favourites.saved.isEmpty())
        assertTrue(fakes.favourites.unpinned.isEmpty())
    }

    @Test
    fun aSecondTapWhileThePinIsInFlightIsIgnored() = runMealFormTest {
        val fakes = InsulinFakes()
        val viewModel = openedEditor(fakes)
        val gate = CompletableDeferred<Unit>()
        fakes.favourites.saveGate = gate

        viewModel.mealForm.onMealFavouriteToggled()
        runCurrent()
        viewModel.mealForm.onMealFavouriteToggled()
        gate.complete(Unit)
        advanceUntilIdle()

        assertEquals(1, fakes.favourites.saved.size)
    }

    @Test
    fun aStorageFailureIsLoggedOnceByTheUseCaseAndKeepsTheState() = runMealFormTest {
        val fakes = InsulinFakes()
        val logger = FakeLogger()
        val viewModel = openedEditor(fakes, logger = logger)
        fakes.favourites.saveFailure = IllegalStateException("Porridge 41 g")

        viewModel.mealForm.onMealFavouriteToggled()
        advanceUntilIdle()

        assertEquals("diary.favourite_write_failed", logger.records.single().eventCode.value)
        assertTrue(viewModel.state.value.isOpen)
        assertFalse(viewModel.state.value.meal.hasMealFavourite())
    }

    @Test
    fun anUnexpectedFailureIsLoggedOnceAsUiMealFavouriteFailed() = runMealFormTest {
        val fakes = InsulinFakes()
        val logger = FakeLogger()
        // Call 1 is the tap TraceId; call 2 is pinMeal's favourite id, which the use case does not wrap.
        val viewModel = openedEditor(fakes, logger = logger, idGenerator = FakeIdGenerator(failureOnCall = 2))

        viewModel.mealForm.onMealFavouriteToggled()
        advanceUntilIdle()

        assertEquals("ui.meal_favourite_failed", logger.records.single().eventCode.value)
        assertTrue(fakes.favourites.saved.isEmpty())
    }

    @Test
    fun theChipIsIgnoredWhileTheMealIsBeingDeleted() = runMealFormTest {
        val fakes = InsulinFakes()
        val viewModel = openedEditor(fakes)
        val gate = CompletableDeferred<Unit>()
        fakes.meal.softDeleteGate = gate
        viewModel.recordActions.onDeleteRequested()
        viewModel.recordActions.onDeleteConfirmed()
        runCurrent()
        assertTrue(viewModel.state.value.isDeleting)

        viewModel.mealForm.onMealFavouriteToggled()
        gate.complete(Unit)
        advanceUntilIdle()

        assertTrue(fakes.favourites.saved.isEmpty())
        assertTrue(fakes.favourites.unpinned.isEmpty())
        assertFalse(viewModel.state.value.isOpen)
    }

    @Test
    fun aMealDeletedMeanwhileLeavesTheEditorOpenWithoutALog() = runMealFormTest {
        val fakes = InsulinFakes()
        val logger = FakeLogger()
        val viewModel = openedEditor(fakes, logger = logger)
        fakes.meal.softDelete(STORED_MEAL_ID, 1L)

        viewModel.mealForm.onMealFavouriteToggled()
        advanceUntilIdle()

        assertTrue(viewModel.state.value.isOpen)
        assertTrue(logger.records.isEmpty())
        assertTrue(fakes.favourites.saved.isEmpty())
    }

    @Test
    fun theEditorObservesFavouritesWhileOpenAndStopsWhenItCloses() = runMealFormTest {
        val fakes = InsulinFakes()
        val viewModel = openedEditor(fakes)
        assertEquals(1, fakes.favourites.activeObservers)

        viewModel.onDismissRequested()
        advanceUntilIdle()

        assertFalse(viewModel.state.value.isOpen)
        assertEquals(0, fakes.favourites.activeObservers)
    }

    private fun TestScope.openedEditor(
        fakes: InsulinFakes,
        meal: MealReading = storedMeal(),
        logger: FakeLogger = FakeLogger(),
        idGenerator: FakeIdGenerator = FakeIdGenerator(),
    ): ComposerViewModel {
        val viewModel = createComposerViewModel(insulin = fakes, logger = logger, idGenerator = idGenerator)
        viewModel.openMeal(meal, fakes.meal)
        advanceUntilIdle()
        return viewModel
    }
}
