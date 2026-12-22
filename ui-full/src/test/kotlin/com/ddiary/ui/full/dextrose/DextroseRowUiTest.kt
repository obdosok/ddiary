package com.ddiary.ui.full.dextrose

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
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
class DextroseRowUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    private var adds = 0
    private var undos = 0
    private val actions = DextroseRowActions(onAdd = { adds += 1 }, onUndo = { undos += 1 })

    private fun showRow(ui: DextroseRowUi) = composeRule.setContent { DdiaryTheme { dextroseRow(ui, actions) } }

    @Test
    fun rowShowsTheWeightAndAddLogsOneTablet() {
        showRow(DextroseRowUi(tabletGrams = 4.0, count = 0, lastTapMs = 0L, storageError = false))

        composeRule.onNodeWithText("Dextrose · 4 g per tablet").assertIsDisplayed()
        composeRule.onNodeWithText("Undo").assertDoesNotExist()
        composeRule.onNodeWithText("Add").performClick()
        assertEquals(1, adds)
    }

    @Test
    fun rowWithoutWeightShowsOnlyTheTitle() {
        showRow(DextroseRowUi(tabletGrams = null, count = 0, lastTapMs = 0L, storageError = false))

        composeRule.onNodeWithText("Dextrose").assertIsDisplayed()
        composeRule.onNodeWithText("Add").assertIsDisplayed()
    }

    @Test
    fun rowWithACountShowsTabletsGramsAndUndo() {
        showRow(DextroseRowUi(tabletGrams = 4.0, count = 3, lastTapMs = 0L, storageError = false))

        composeRule.onNodeWithText("Dextrose").assertIsDisplayed()
        composeRule.onNodeWithText("3 tablets · 12 g", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("Undo").performClick()
        assertEquals(1, undos)
    }

    @Test
    fun storageFailureIsShownInTheRow() {
        showRow(DextroseRowUi(tabletGrams = 4.0, count = 0, lastTapMs = 0L, storageError = true))

        composeRule.onNodeWithText("Couldn't save the tablet.").assertIsDisplayed()
    }

    @Test
    fun dialogStartsEmptyWithSaveOffAndSavesAValidWeight() {
        val saved = mutableListOf<Double>()
        composeRule.setContent {
            DdiaryTheme { dextroseWeightDialogContent(currentGrams = null, onSave = { saved += it }, onDismiss = {}) }
        }

        composeRule.onNodeWithText("Save").assertIsNotEnabled()
        composeRule.onNodeWithText("Grams of dextrose in one tablet").performTextInput("25")
        composeRule.onNodeWithText("Enter 0.5 to 20 g").assertIsDisplayed()
        composeRule.onNodeWithText("Save").assertIsNotEnabled()
    }

    @Test
    fun dialogSavesTheTypedValidWeight() {
        val saved = mutableListOf<Double>()
        composeRule.setContent {
            DdiaryTheme { dextroseWeightDialogContent(currentGrams = null, onSave = { saved += it }, onDismiss = {}) }
        }

        composeRule.onNodeWithText("Grams of dextrose in one tablet").performTextInput("3.5")
        composeRule.onNodeWithText("Save").assertIsEnabled().performClick()

        assertEquals(listOf(3.5), saved)
    }
}
