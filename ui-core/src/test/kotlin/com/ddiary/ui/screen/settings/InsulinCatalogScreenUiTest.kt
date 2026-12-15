package com.ddiary.ui.screen.settings

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.ddiary.domain.insulin.InsulinCategory
import com.ddiary.ui.theme.DdiaryTheme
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
class InsulinCatalogScreenUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun listsBolusAndBasalGroupsAndBuiltInTimings() {
        composeRule.setContent {
            DdiaryTheme(darkTheme = false) {
                insulinCatalogScreen(
                    state = InsulinCatalogUiState(
                        bolus = listOf(
                            catalogEntry("fiasp", "Fiasp", InsulinCategory.BOLUS).copy(
                                onset = "~5 min",
                                peak = "30–90 min",
                                totalDuration = "3–5 h",
                            ),
                            catalogEntry("custom", "Custom", InsulinCategory.BOLUS, isBuiltIn = false),
                        ),
                        basal = listOf(catalogEntry("lantus", "Lantus", InsulinCategory.BASAL)),
                    ),
                    contentPadding = PaddingValues(),
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Bolus").assertIsDisplayed()
        composeRule.onNodeWithText("Basal").assertIsDisplayed()
        composeRule.onNodeWithText("Fiasp").assertIsDisplayed().assertHeightIsAtLeast(48.dp)
        composeRule.onNodeWithText("~5 min · 30–90 min · 3–5 h").assertIsDisplayed()
        composeRule.onNodeWithText("Custom").assertIsDisplayed()
        composeRule.onNodeWithText("Lantus").assertIsDisplayed()
    }

    @Test
    fun addButtonAndCustomRowsAreClickableButBuiltInsAreNot() {
        var addClicks = 0
        val edits = mutableListOf<String>()
        composeRule.setContent {
            DdiaryTheme(darkTheme = false) {
                insulinCatalogScreen(
                    state = InsulinCatalogUiState(
                        bolus = listOf(
                            catalogEntry("fiasp", "Fiasp", InsulinCategory.BOLUS),
                            catalogEntry("custom", "Custom", InsulinCategory.BOLUS, isBuiltIn = false),
                        ),
                        basal = emptyList(),
                    ),
                    onAddClick = { addClicks += 1 },
                    onEntryClick = { edits += it },
                    contentPadding = PaddingValues(),
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Add insulin")
            .assertIsDisplayed()
            .assertHasClickAction()
            .performClick()
        composeRule.onNodeWithText("Fiasp").assertHasNoClickAction()
        composeRule.onNodeWithText("Custom").assertHasClickAction().performClick()
        composeRule.waitForIdle()

        assertEquals(1, addClicks)
        assertEquals(listOf("custom"), edits)
    }
}
