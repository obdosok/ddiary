package com.ddiary.ui.screen.composer

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import com.ddiary.diary.MealReading
import com.ddiary.domain.EventTime
import com.ddiary.domain.meal.Macronutrients
import com.ddiary.domain.meal.MealComponent
import com.ddiary.domain.meal.MealRecord
import com.ddiary.domain.meal.NaturalUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "en-rUS-w411dp-h891dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ComposerMealTogetherUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val meals = FakeMealRepository()

    private fun form(vararg history: MealReading): ComposerViewModel {
        history.forEach(meals::seed)
        val vm = createComposerViewModel(insulin = InsulinFakes(meal = meals)).apply { onOpened() }
        vm.addSliceComponent(name = "Oats")
        vm.mealForm.onComponentCollapsed()
        composeRule.showComposerSheet(vm)
        composeRule.waitForIdle()
        return vm
    }

    @Test
    fun theHeaderAndRowsAppearAfterAddingAComponent() {
        form(basket("a", 1, "Oats", "Milk"), basket("b", 2, "Oats", "Milk", "Jam"), basket("c", 3, "Oats", "Jam"))

        composeRule.onNodeWithText("USUALLY TOGETHER WITH OATS").assertIsDisplayed()
        composeRule.onNodeWithText("Milk").assertIsDisplayed()
        composeRule.onAllNodesWithText("together 2 times").assertCountEquals(2)
        composeRule.onNodeWithText("Jam").assertIsDisplayed()
    }

    @Test
    fun aTapAppendsTheNameAndTheSuggestionsRecompute() {
        val vm = form(
            basket("a", 1, "Oats", "Milk"),
            basket("b", 2, "Oats", "Milk", "Jam"),
            basket("c", 3, "Oats", "Jam"),
        )

        composeRule.onNodeWithText("Milk").performClick()
        composeRule.waitForIdle()

        assertEquals(listOf("Oats", "Milk"), vm.state.value.meal.components.map { it.nameText })
        composeRule.onNodeWithText("USUALLY TOGETHER WITH OATS AND MILK").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Jam").assertIsDisplayed()
    }

    @Test
    fun withoutSuggestionsTheRepeatListStays() {
        form(basket("a", 1, "Oats", "Milk"))

        composeRule.onNodeWithText("REPEAT").assertIsDisplayed()
        composeRule.onNodeWithText("USUALLY TOGETHER", substring = true).assertDoesNotExist()
    }

    @Test
    fun typingShowsTheSearchInsteadOfTheSuggestions() {
        form(basket("a", 1, "Oats", "Milk"), basket("b", 2, "Oats", "Milk"))
        composeRule.onNodeWithText("USUALLY TOGETHER WITH OATS").assertIsDisplayed()

        val field = hasSetTextAction() and hasText("Add more")
        composeRule.onNode(field).performScrollTo().performClick()
        composeRule.onNode(field).performTextInput("Mi")
        composeRule.waitForIdle()

        composeRule.onNodeWithText("USUALLY TOGETHER", substring = true).assertDoesNotExist()
    }

    private fun basket(id: String, daysAgo: Int, vararg names: String) = MealReading(
        id = id,
        meal = MealRecord(
            text = "",
            components = names.map {
                MealComponent(
                    name = it,
                    naturalUnit = NaturalUnit.G,
                    unitCount = 100.0,
                    macrosPerUnit = Macronutrients(carbsGrams = 0.1, proteinGrams = 0.0, fatGrams = 0.0),
                )
            },
        ),
        eventTime = EventTime(epochMs(2026, 12, 14, 12, 0) - daysAgo * 86_400_000L, 0),
        externalId = null,
        updatedAtMs = daysAgo.toLong(),
    )
}
