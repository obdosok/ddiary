package com.ddiary.ui.shell

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.ddiary.diary.GlucoseReading
import com.ddiary.domain.EventTime
import com.ddiary.domain.SourceId
import com.ddiary.domain.glucose.GlucosePlausibilityStatus
import com.ddiary.domain.glucose.GlucoseValue
import com.ddiary.ui.screen.composer.ComposerViewModel
import com.ddiary.ui.screen.composer.createComposerViewModel
import com.ddiary.ui.screen.home.HomeViewModel
import com.ddiary.ui.screen.home.createHomeViewModel
import com.ddiary.ui.screen.manualglucose.FakeGlucoseRepository
import com.ddiary.ui.theme.DdiaryTheme
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "en-rUS-w411dp-h891dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AppShellUiTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun bottomBarShowsHomeHistoryAddAndSettingsWithHomeSelected() {
        showShell()
        composeRule.onNodeWithText("Home").assertIsDisplayed().assertIsSelected().assertHeightIsAtLeast(48.dp)
        composeRule.onNodeWithText("History").assertIsDisplayed().assertHeightIsAtLeast(48.dp)
        composeRule.onNodeWithText("Settings").assertIsDisplayed().assertHeightIsAtLeast(48.dp)
        composeRule.onNodeWithContentDescription("New entry").assertIsDisplayed().assertHeightIsAtLeast(48.dp)
    }

    @Test
    fun addOpensTheComposerSheet() {
        val (_, composer) = showShell()
        composeRule.onNodeWithContentDescription("New entry").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Glucose value").assertIsDisplayed()
        assertTrue(composer.state.value.isOpen)
    }

    @Test
    fun historyPlaceholderOpensAndBackReturnsHome() {
        showShell()
        composeRule.onNodeWithText("History").performClick()
        composeRule.waitForIdle()
        composeRule.onAllNodesWithText("History").assertCountEquals(2)
        pressBack()
        composeRule.waitForIdle()
        composeRule.onAllNodesWithText("History").assertCountEquals(1)
        composeRule.onNodeWithText("Home").assertIsSelected()
    }

    @Test
    fun settingsPlaceholderOpensAndBackReturnsHome() {
        showShell()
        composeRule.onNodeWithText("Settings").performClick()
        composeRule.waitForIdle()
        composeRule.onAllNodesWithText("Settings").assertCountEquals(2)
        pressBack()
        composeRule.waitForIdle()
        composeRule.onAllNodesWithText("Settings").assertCountEquals(1)
        composeRule.onNodeWithText("Home").assertIsSelected()
    }

    @Test
    fun backOnHomeExitsTheActivity() {
        showShell()
        pressBack()
        composeRule.waitForIdle()
        assertTrue(composeRule.activity.isFinishing)
    }

    @Test
    fun fullHistoryButtonNavigatesToTheHistoryPlaceholder() {
        val repository = FakeGlucoseRepository()
        val base = 1_800_000_000_000L
        repository.emit(
            listOf(
                GlucoseReading(
                    id = "a",
                    value = GlucoseValue.fromMgDl(124.0),
                    status = GlucosePlausibilityStatus.OK,
                    eventTime = EventTime(base, utcOffsetSeconds = 0),
                    source = SourceId.MANUAL,
                    externalId = null,
                    updatedAtMs = 0L,
                ),
            ),
        )
        showShell(repository = repository)
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Full history").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onAllNodesWithText("History").assertCountEquals(2)
        composeRule.onNodeWithText("Home").assertIsDisplayed()
        assertFalse(composeRule.activity.isFinishing)
    }

    private fun showShell(
        repository: FakeGlucoseRepository = FakeGlucoseRepository(),
    ): Pair<HomeViewModel, ComposerViewModel> {
        val home = createHomeViewModel(repository = repository)
        val composer = createComposerViewModel(repository = repository)
        composeRule.setContent {
            DdiaryTheme(darkTheme = false) {
                appShell(homeViewModel = home, composerViewModel = composer)
            }
        }
        composeRule.waitForIdle()
        return home to composer
    }

    private fun pressBack() {
        composeRule.runOnUiThread {
            composeRule.activity.onBackPressedDispatcher.onBackPressed()
        }
    }
}
