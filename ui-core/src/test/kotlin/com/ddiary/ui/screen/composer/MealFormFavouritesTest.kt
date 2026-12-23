package com.ddiary.ui.screen.composer

import com.ddiary.common.LogEventCode
import com.ddiary.diary.Favourite
import com.ddiary.diary.FavouriteKind
import com.ddiary.domain.meal.MacroSource
import com.ddiary.domain.meal.Macronutrients
import com.ddiary.domain.meal.MealComponent
import com.ddiary.domain.meal.NaturalUnit
import com.ddiary.ui.screen.manualglucose.FakeIdGenerator
import com.ddiary.ui.screen.manualglucose.FakeLogger
import java.io.IOException
import kotlin.coroutines.cancellation.CancellationException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.advanceUntilIdle

class MealFormFavouritesTest {
    @Test
    fun observedFavouritesArriveAfterOpening() = runMealFormTest {
        val harness = createMealHarness(this)
        harness.favouriteRepository.seed(componentFavourite())
        harness.controller.onOpened()
        advanceUntilIdle()

        assertEquals(listOf("Oats"), harness.meal.favourites.map { it.name })
    }

    @Test
    fun aComponentFavouriteTapAddsTheComponentExactlyAndSetsTheDescription() = runMealFormTest {
        val harness = createMealHarness(this)
        harness.favouriteRepository.seed(componentFavourite())
        harness.controller.onOpened()
        advanceUntilIdle()

        harness.controller.onQuickMealPicked(harness.meal.quick.single())

        assertEquals("Oats", harness.meal.description)
        val draft = harness.meal.components.single()
        assertNull(harness.meal.expandedKey)
        assertEquals(oatsComponent(), draft.toMealComponentOrNull())
    }

    @Test
    fun aFavouriteTapAppendsToANonEmptyFormAndKeepsItsNameAndFactor() = runMealFormTest {
        val harness = createMealHarness(this)
        harness.favouriteRepository.seed(mealFavourite(portionFactor = 1.5))
        harness.controller.onOpened()
        advanceUntilIdle()
        harness.controller.onComponentAdded("Rice")

        harness.controller.onQuickMealPicked(harness.meal.quick.single())

        assertEquals(listOf("Rice", "Oats"), harness.meal.components.map { it.nameText })
        assertEquals("", harness.meal.description)
        assertEquals(1.0, harness.meal.portionFactor)
    }

    @Test
    fun severalChipTapsBuildOneMeal() = runMealFormTest {
        val harness = createMealHarness(this)
        harness.favouriteRepository.seed(componentFavourite())
        harness.controller.onOpened()
        advanceUntilIdle()
        val chip = harness.meal.quick.single()

        harness.controller.onQuickMealPicked(chip)
        harness.controller.onQuickMealPicked(chip)

        assertEquals(listOf("Oats", "Oats"), harness.meal.components.map { it.nameText })
    }

    @Test
    fun tapThenSaveLogsTheFavouriteWithNoOtherInput() = runMealFormTest {
        val harness = createMealHarness(this)
        harness.favouriteRepository.seed(componentFavourite())
        harness.controller.onOpened()
        advanceUntilIdle()
        harness.controller.onQuickMealPicked(harness.meal.quick.single())

        harness.controller.onSaveClicked()
        advanceUntilIdle()

        val saved = harness.mealRepository.inserted.single().meal
        assertEquals(listOf(oatsComponent()), saved.components)
        assertEquals(1.0, saved.portionFactor)
        assertEquals("Oats", saved.text)
    }

    @Test
    fun aMealFavouriteSavesItsAmountsMultipliedByItsFactor() = runMealFormTest {
        val harness = createMealHarness(this)
        harness.favouriteRepository.seed(mealFavourite(portionFactor = 1.5))
        harness.controller.onOpened()
        advanceUntilIdle()
        harness.controller.onQuickMealPicked(harness.meal.quick.single())

        harness.controller.onSaveClicked()
        advanceUntilIdle()

        val saved = harness.mealRepository.inserted.single().meal
        assertEquals(1.0, saved.portionFactor)
        assertEquals("Porridge", saved.text)
        assertEquals(listOf(oatsComponent().scale(1.5)), saved.components)
    }

    @Test
    fun theStarPinsThenUnpinsTheComponentAndShowsTheObservedState() = runMealFormTest {
        val harness = createMealHarness(this)
        harness.controller.onOpened()
        advanceUntilIdle()
        val key = addSliceOats(harness.controller)
        assertFalse(harness.meal.hasComponentFavourite("Oats"))

        harness.controller.onFavouriteToggled(key)
        advanceUntilIdle()
        assertEquals("Oats", harness.favouriteRepository.saved.single().name)
        assertTrue(harness.meal.hasComponentFavourite("Oats"))

        harness.controller.onFavouriteToggled(key)
        advanceUntilIdle()
        assertEquals(listOf(FavouriteKind.COMPONENT to "Oats"), harness.favouriteRepository.unpinned)
        assertFalse(harness.meal.hasComponentFavourite("Oats"))
    }

    @Test
    fun anInvalidDraftIsNotPinnedAndShowsItsErrors() = runMealFormTest {
        val harness = createMealHarness(this)
        harness.controller.onOpened()
        harness.controller.onComponentAdded("Oats")
        val key = requireNotNull(harness.meal.expandedKey)

        harness.controller.onFavouriteToggled(key)
        advanceUntilIdle()

        assertTrue(harness.favouriteRepository.saved.isEmpty())
        assertNotNull(harness.meal.errors[key]?.carbs)
        assertEquals(key, harness.meal.expandedKey)
    }

    @Test
    fun aSecondStarTapWhileAPinIsInFlightIsIgnored() = runMealFormTest {
        val harness = createMealHarness(this)
        harness.controller.onOpened()
        advanceUntilIdle()
        val key = addSliceOats(harness.controller)
        val gate = CompletableDeferred<Unit>()
        harness.favouriteRepository.saveGate = gate

        harness.controller.onFavouriteToggled(key)
        harness.controller.onFavouriteToggled(key)
        gate.complete(Unit)
        advanceUntilIdle()

        assertEquals(1, harness.favouriteRepository.saved.size)
    }

    @Test
    fun aFavouritesReadFailureLogsOnceAndLeavesTheListEmpty() = runMealFormTest {
        val harness = createMealHarness(this)
        harness.favouriteRepository.observeFailure = IllegalStateException("disk")

        harness.controller.onOpened()
        advanceUntilIdle()

        assertTrue(harness.meal.favourites.isEmpty())
        assertEquals(1, harness.logger.countLogs("ui.meal_favourites_failed"))
    }

    @Test
    fun aFailedPinLogsOnceAndLeavesTheStateUnchanged() = runMealFormTest {
        val harness = createMealHarness(this)
        harness.favouriteRepository.saveFailure = IOException("disk full")
        harness.controller.onOpened()
        val key = addSliceOats(harness.controller)

        harness.controller.onFavouriteToggled(key)
        advanceUntilIdle()

        assertTrue(harness.favouriteRepository.saved.isEmpty())
        assertFalse(harness.meal.hasComponentFavourite("Oats"))
        assertEquals(listOf("Oats"), harness.meal.components.map { it.nameText })
        // FavouritesUseCase logs the Storage failure once; the form does not log it again.
        assertEquals(1, harness.logger.countLogs("diary.favourite_write_failed"))
        assertEquals(0, harness.logger.countLogs("ui.meal_favourite_failed"))
    }

    @Test
    fun anUnexpectedWriteFailureIsLoggedOnceByTheForm() = runMealFormTest {
        // Call 1 is the tap TraceId; call 2 is pinComponent's favourite id, which the use case does not wrap.
        val harness = createMealHarness(this, idGenerator = FakeIdGenerator(failureOnCall = 2))
        harness.controller.onOpened()
        val key = addSliceOats(harness.controller)

        harness.controller.onFavouriteToggled(key)
        advanceUntilIdle()

        assertTrue(harness.favouriteRepository.saved.isEmpty())
        assertEquals(1, harness.logger.countLogs("ui.meal_favourite_failed"))
        assertEquals(0, harness.logger.countLogs("diary.favourite_write_failed"))
    }

    @Test
    fun tappingAComponentFavouriteAfterAnEmptySaveClearsTheNoComponentsError() = runMealFormTest {
        val harness = createMealHarness(this)
        harness.favouriteRepository.seed(componentFavourite())
        harness.controller.onOpened()
        advanceUntilIdle()
        harness.controller.onSaveClicked()
        assertTrue(harness.meal.noComponentsError)

        harness.controller.onQuickMealPicked(harness.meal.quick.single())

        assertFalse(harness.meal.noComponentsError)
        assertEquals(listOf("Oats"), harness.meal.components.map { it.nameText })
    }

    @Test
    fun tappingAMealFavouriteAfterAnEmptySaveClearsTheNoComponentsError() = runMealFormTest {
        val harness = createMealHarness(this)
        harness.favouriteRepository.seed(mealFavourite(portionFactor = 1.0))
        harness.controller.onOpened()
        advanceUntilIdle()
        harness.controller.onSaveClicked()
        assertTrue(harness.meal.noComponentsError)

        harness.controller.onQuickMealPicked(harness.meal.quick.single())

        assertFalse(harness.meal.noComponentsError)
        assertEquals("Porridge", harness.meal.description)
    }

    @Test
    fun aFailedUnpinLogsOnceAndKeepsTheFavourite() = runMealFormTest {
        val harness = createMealHarness(this)
        harness.favouriteRepository.seed(componentFavourite())
        harness.favouriteRepository.unpinFailure = IOException("disk full")
        harness.controller.onOpened()
        advanceUntilIdle()
        val key = addSliceOats(harness.controller)

        harness.controller.onFavouriteToggled(key)
        advanceUntilIdle()

        assertTrue(harness.favouriteRepository.unpinned.isEmpty())
        assertTrue(harness.meal.hasComponentFavourite("Oats"))
        assertEquals(1, harness.logger.countLogs("diary.favourite_write_failed"))
        assertEquals(0, harness.logger.countLogs("ui.meal_favourite_failed"))
    }

    @Test
    fun cancellationOfTheFavouritesReadIsNotLogged() = runMealFormTest {
        val harness = createMealHarness(this)
        harness.favouriteRepository.observeFailure = CancellationException("stopped")

        harness.controller.onOpened()
        advanceUntilIdle()

        assertEquals(0, harness.logger.countLogs("ui.meal_favourites_failed"))
    }

    private fun FakeLogger.countLogs(code: String): Int = records.count { it.eventCode == LogEventCode(code) }
}

internal fun oatsComponent(): MealComponent = MealComponent(
    name = "Oats",
    naturalUnit = NaturalUnit.SLICE,
    unitCount = 1.5,
    macrosPerUnit = Macronutrients(carbsGrams = 12.345, proteinGrams = 3.25, fatGrams = 1.5),
    gramsPerUnit = 35.0,
    texture = null,
    isDish = false,
    macroSource = MacroSource.MANUAL,
)

internal fun componentFavourite(): Favourite = Favourite(
    kind = FavouriteKind.COMPONENT,
    name = "Oats",
    components = listOf(oatsComponent()),
    portionFactor = 1.0,
    pinnedAtMs = 1L,
)

internal fun mealFavourite(portionFactor: Double): Favourite = Favourite(
    kind = FavouriteKind.MEAL,
    name = "Porridge",
    components = listOf(oatsComponent()),
    portionFactor = portionFactor,
    pinnedAtMs = 2L,
)

internal fun addSliceOats(controller: MealFormController, carbs: String = "30"): Long {
    controller.onComponentAdded("Oats")
    val key = requireNotNull(controller.store.current().meal.expandedKey)
    controller.onUnitSelected(key, "slice")
    controller.onComponentCountChanged(key, "1")
    controller.onComponentCarbsChanged(key, carbs)
    controller.onComponentProteinChanged(key, "5")
    controller.onComponentFatChanged(key, "3")
    return key
}
