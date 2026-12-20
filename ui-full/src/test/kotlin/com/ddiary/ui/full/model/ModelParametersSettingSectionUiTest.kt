package com.ddiary.ui.full.model

import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.ddiary.domain.glucose.DisplayUnit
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
class ModelParametersSettingSectionUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    private var clicks = 0

    private fun show(model: ModelParametersModel?) {
        composeRule.setContent {
            DdiaryTheme { modelParametersSettingSection(model, onClick = { clicks += 1 }) }
        }
    }

    @Test
    fun theRowOpensTheScreenAndSummarisesTheDefaults() {
        show(sampleModel)
        composeRule.onNodeWithText("Profile and model").assertIsDisplayed()
        composeRule.onNodeWithText("Weight set · ISF default · carb factor default").assertIsDisplayed()
        composeRule.onNodeWithText("Model parameters").assertHeightIsAtLeast(48.dp).performClick()
        assertEquals(1, clicks)
    }

    @Test
    fun theSummaryNamesManualAndMissingValues() {
        show(
            sampleModel.copy(isf = ResolvedValue(45.0, ModelOrigin.MANUAL), carbFactor = null),
        )
        composeRule.onNodeWithText("Weight set · ISF manual · carb factor no value").assertIsDisplayed()
    }

    @Test
    fun withoutBodyWeightTheSummaryIsTheMissingWeightLine() {
        show(sampleModel.copy(bodyWeightKg = null))
        composeRule.onNodeWithText("Body weight not set").assertIsDisplayed()
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "ru-rRU-w411dp-h891dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ModelParametersRussianUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun theScreenIsInRussianWithTheSpecStrings() {
        val state = ModelParametersUiState(model = sampleModel.copy(carbFactor = null))
        composeRule.setContent {
            DdiaryTheme {
                modelParametersScreen(state, DisplayUnit.MG_DL, ModelParametersActions())
            }
        }
        composeRule.onNodeWithText("Параметры модели").assertIsDisplayed()
        composeRule.onNodeWithText("Без углеводного коэффициента прогноз не учитывает углеводы.").assertIsDisplayed()
        composeRule.onNodeWithText("80,0 кг").assertIsDisplayed()
        composeRule.onNodeWithText("пик 55 мин · действие 5 ч").assertIsDisplayed()
    }
}
