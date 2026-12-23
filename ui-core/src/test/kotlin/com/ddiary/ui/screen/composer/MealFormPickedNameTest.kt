package com.ddiary.ui.screen.composer

import com.ddiary.diary.AiAvailability
import com.ddiary.diary.RepeatComponent
import com.ddiary.diary.RepeatMealDraft
import com.ddiary.domain.meal.MacroSource
import com.ddiary.domain.meal.MealDuration
import com.ddiary.domain.meal.NaturalUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle

// T10.89 (UI spec 0003 section 2a): the name of a picked or repeated meal.
@OptIn(ExperimentalCoroutinesApi::class)
class MealFormPickedNameTest {

    private val analysis = FakeMealAiAnalysis()

    private fun TestScope.harness(): MealControllerHarness {
        val h = createMealHarness(this)
            .withAi(MealAiSupport(FakeAiAccess(AiAvailability.Ready), analysis))
        h.controller.onOpened(showFavourites = false)
        return h
    }

    private fun MealControllerHarness.pick(name: String = "Breakfast", source: MacroSource = MacroSource.HISTORY) {
        controller.applyMealPick(
            text = name,
            drafts = listOf(
                mealDraft().copy(key = 101, nameText = "Bread", macroSource = source),
                mealDraft().copy(key = 102, nameText = "Butter", macroSource = source),
            ),
            portionFactor = 1.0,
            duration = MealDuration.ABOUT_15,
        )
    }

    private fun MealControllerHarness.removeAll(vararg keys: Long) = keys.forEach(controller::onComponentRemoved)

    @Test
    fun theNameStaysWhileOneOfThePickedComponentsIsLeft() = runMealFormTest {
        val h = harness()
        h.pick()
        h.controller.onComponentAdded("Jam")

        h.removeAll(101)

        assertEquals("Breakfast", h.meal.description)
    }

    @Test
    fun theNameIsDroppedWithTheLastPickedComponent() = runMealFormTest {
        val h = harness()
        h.pick()
        h.controller.onComponentAdded("Jam")

        h.removeAll(101, 102)

        assertEquals("", h.meal.description)
        assertEquals("Jam", h.meal.mealText())
    }

    @Test
    fun aNameTheUserTypedStays() = runMealFormTest {
        val h = harness()
        h.pick()
        h.controller.onDescriptionChanged("My breakfast")

        h.removeAll(101, 102)

        assertEquals("My breakfast", h.meal.description)
    }

    @Test
    fun aTypedNameIsNotReplacedByAPickIntoAFormWithoutComponents() = runMealFormTest {
        val h = harness()
        h.controller.onDescriptionChanged("My breakfast")

        h.pick()

        assertEquals("My breakfast", h.meal.description)
        h.removeAll(101, 102)
        assertEquals("My breakfast", h.meal.description)
    }

    @Test
    fun aNewPickAfterADroppedNameNamesTheMealAgain() = runMealFormTest {
        val h = harness()
        h.pick()
        h.removeAll(101, 102)

        h.pick("Lunch")

        assertEquals("Lunch", h.meal.description)
    }

    @Test
    fun theSavedNameStaysInTheEditor() = runMealFormTest {
        val h = harness()
        h.store.updateMeal {
            it.copy(
                description = "Saved name",
                components = listOf(mealDraft()),
                openingDescription = "Saved name",
                openingComponents = listOf(mealDraft()),
            )
        }

        h.removeAll(1)
        h.pick()
        h.removeAll(101, 102)

        assertEquals("Saved name", h.meal.description)
    }

    @Test
    fun aRepeatedMealsNameIsDroppedWithItsComponents() = runMealFormTest {
        val h = harness()
        h.controller.openRepeat(
            RepeatMealDraft(
                text = "Porridge with oats",
                eventTime = h.store.current().time.selected,
                components = listOf(
                    RepeatComponent("Oats", NaturalUnit.G, 100.0, 0.6, 0.1, 0.1, null, null, false, null),
                ),
                portionFactor = 1.0,
                duration = null,
            ),
        )
        val keys = h.meal.components.map { it.key }.toLongArray()
        assertEquals("Porridge with oats", h.meal.description)

        h.removeAll(*keys)

        assertEquals("", h.meal.description)
    }

    @Test
    fun anAiAnswerThatReplacesThePickedComponentsDropsThePickedName() = runMealFormTest {
        val h = harness()
        h.pick(source = MacroSource.LLM)

        h.controller.onSearchChanged("two boiled eggs")
        h.controller.onParseWithAi()
        advanceUntilIdle()

        assertEquals(listOf("Boiled egg"), h.meal.components.map { it.nameText })
        assertEquals("", h.meal.description)
    }
}
