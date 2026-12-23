package com.ddiary.ui.screen.composer

import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.height
import androidx.compose.ui.Modifier
import com.ddiary.ui.theme.DdiaryTheme
import kotlin.test.Test
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "en-rUS-w411dp-h891dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ComposerImeVisibilityUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    private var imeVisible by mutableStateOf(false)
    private val meals = FakeMealRepository()
    private val library = FakeFoodDefaults(listOf(libraryBread(), libraryRice()))

    private fun show(windowHeightDp: Int? = null): ComposerViewModel {
        val vm = createComposerViewModel(
            insulin = InsulinFakes(meal = meals, foodDefaults = library),
        ).apply { onOpened() }.withOneComponent()
        composeRule.setContent {
            DdiaryTheme(darkTheme = false) {
                val size = if (windowHeightDp == null) Modifier else Modifier.height(windowHeightDp.dp)
                Column(modifier = size) {
                    sheetContent(
                        state = vm.state.collectAsState().value,
                        viewModel = vm,
                        onShowOnChart = null,
                        imeVisible = imeVisible,
                    )
                }
            }
        }
        composeRule.waitForIdle()
        return vm
    }

    @Test
    fun theHeadAndTimeChipStayWhileTheKeyboardIsOpenOnEveryTab() {
        val vm = show()
        for (tab in listOf(ComposerTab.MEAL, ComposerTab.INSULIN, ComposerTab.GLUCOSE)) {
            composeRule.runOnIdle { vm.onTabSelected(tab) }
            composeRule.waitForIdle()
            composeRule.runOnIdle { imeVisible = true }
            composeRule.waitForIdle()
            composeRule.onNodeWithText("Save").assertIsDisplayed()
            composeRule.onNodeWithText("Now").assertIsDisplayed()
            composeRule.onNodeWithContentDescription("Cancel").assertIsDisplayed()
            // The meal with a component has its total in the head, hidden now; the other tabs keep the tabs.
            composeRule.onAllNodesWithText("Insulin").assertCountEquals(if (tab == ComposerTab.MEAL) 0 else 1)
            composeRule.runOnIdle { imeVisible = false }
            composeRule.waitForIdle()
        }
    }

    @Test
    fun theTotalHeadAndSaveStayFixedWhileTheFormScrolls() {
        show(windowHeightDp = 280)
        composeRule.onNodeWithText("Now").assertIsDisplayed()
        composeRule.onNode(hasScrollAction()).performTouchInput {
            repeat(3) { swipeUp() }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Now").assertIsNotDisplayed()
        composeRule.onNodeWithTag(MEAL_TOTAL_TAG).assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Cancel").assertIsDisplayed()
        composeRule.onNodeWithText("Save").assertIsDisplayed()
    }

    @Test
    fun theMealTotalsLineHidesWhileTheKeyboardIsOpen() {
        show()
        composeRule.runOnIdle { imeVisible = true }
        composeRule.waitForIdle()
        composeRule.onAllNodesWithTag(MEAL_TOTAL_TAG).assertCountEquals(0)
        composeRule.runOnIdle { imeVisible = false }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag(MEAL_TOTAL_TAG).assertIsDisplayed()
    }

    @Test
    fun mealSuggestionsAreDisplayedAfterTypingInASmallWindow() {
        show(windowHeightDp = 360)
        composeRule.runOnIdle { imeVisible = true }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Add more").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNode(hasSetTextAction() and hasText("Add more")).performTextInput("ri")
        composeRule.waitUntil(5_000L) {
            composeRule.onAllNodesWithText("Rice", substring = true).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.waitForIdle()
        composeRule.onNode(hasText("Rice", substring = true) and !hasSetTextAction()).assertIsDisplayed()
    }
}
