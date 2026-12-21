package com.ddiary.ui.screen.composer

import com.ddiary.diary.AiAvailability
import com.ddiary.domain.meal.MealTexture
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle

// T05.20: texture and sugars share come from the AI draft and only pass through the form.
class MealFormAiTextureTest {
    private fun TestScope.rig(): Pair<MealControllerHarness, FakeMealAiAnalysis> {
        val analysis = FakeMealAiAnalysis()
        analysis.responder = {
            respond(listOf(eggs().copy(texture = MealTexture.SOFT, sugarsShare = 0.4)))
        }
        val support = MealAiSupport(FakeAiAccess(AiAvailability.Ready), analysis)
        val h = createMealHarness(this).withAi(support)
        h.controller.onOpened(showFavourites = false)
        return h to analysis
    }

    @Test
    fun anAiComponentKeepsTextureAndSugarsShareIntoTheFormAndTheSavedMeal() = runMealFormTest {
        val (h, _) = rig()
        h.controller.onSearchChanged("two boiled eggs")
        h.controller.onParseWithAi()
        advanceUntilIdle()

        val row = h.meal.components.single()
        assertEquals(MealTexture.SOFT, row.texture)
        assertEquals(0.4, row.toMealComponentOrNull()?.sugarsShare)

        h.controller.onSaveClicked()
        advanceUntilIdle()

        val saved = h.mealRepository.inserted.single().meal.components.single()
        assertEquals(MealTexture.SOFT, saved.texture)
        assertEquals(0.4, saved.sugarsShare)
    }
}
