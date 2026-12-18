package com.ddiary.ui.screen.composer

import com.ddiary.domain.insulin.InsulinUnits
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlinx.coroutines.test.advanceUntilIdle

class MealFormFavouriteObservationTest {
    @Test
    fun closingTheSheetStopsTheFavouritesObservation() = runMealFormTest {
        val favourites = FakeFavouriteRepository()
        val viewModel = createComposerViewModel(insulin = InsulinFakes(favourites = favourites))
        viewModel.onOpened()
        advanceUntilIdle()
        assertEquals(OBSERVERS_PER_SHEET, favourites.activeObservers)

        viewModel.onDismissRequested()
        advanceUntilIdle()

        assertEquals(0, favourites.activeObservers)
    }

    @Test
    fun aSuccessfulMealSaveStopsTheFavouritesObservation() = runMealFormTest {
        val favourites = FakeFavouriteRepository()
        val viewModel = createComposerViewModel(insulin = InsulinFakes(favourites = favourites))
        viewModel.onOpened()
        viewModel.addSliceComponent()

        viewModel.mealForm.onSaveClicked()
        advanceUntilIdle()

        assertFalse(viewModel.state.value.isOpen)
        assertEquals(0, favourites.activeObservers)
    }

    @Test
    fun reopeningAfterCloseStartsExactlyOneObservation() = runMealFormTest {
        val favourites = FakeFavouriteRepository()
        val viewModel = createComposerViewModel(insulin = InsulinFakes(favourites = favourites))
        viewModel.onOpened()
        advanceUntilIdle()
        viewModel.onDismissRequested()
        advanceUntilIdle()

        viewModel.onOpened()
        advanceUntilIdle()

        assertEquals(OBSERVERS_PER_SHEET, favourites.activeObservers)
        assertEquals(2 * OBSERVERS_PER_SHEET, favourites.observeStarts)
    }

    @Test
    fun openingTwiceWithoutClosingDoesNotDuplicateTheObservation() = runMealFormTest {
        val favourites = FakeFavouriteRepository()
        val viewModel = createComposerViewModel(insulin = InsulinFakes(favourites = favourites))
        viewModel.onOpened()
        viewModel.onOpened()
        advanceUntilIdle()

        assertEquals(OBSERVERS_PER_SHEET, favourites.activeObservers)
    }

    @Test
    fun aBasalReminderOpeningStopsTheObservation() = runMealFormTest {
        val favourites = FakeFavouriteRepository()
        val viewModel = createComposerViewModel(insulin = InsulinFakes(favourites = favourites))
        viewModel.onOpened()
        advanceUntilIdle()

        viewModel.onOpenedForBasal(LANTUS, InsulinUnits(14.0))
        advanceUntilIdle()

        assertEquals(0, favourites.activeObservers)
    }

    @Test
    fun anEditOpeningStopsTheObservation() = runMealFormTest {
        val favourites = FakeFavouriteRepository()
        val viewModel = createComposerViewModel(insulin = InsulinFakes(favourites = favourites))
        viewModel.onOpened()
        advanceUntilIdle()

        viewModel.onEditOpened("missing-record")
        advanceUntilIdle()

        assertEquals(0, favourites.activeObservers)
    }

    private companion object {
        // The star list and the "Usually at this time" chips each observe the favourites.
        const val OBSERVERS_PER_SHEET = 2
    }
}
