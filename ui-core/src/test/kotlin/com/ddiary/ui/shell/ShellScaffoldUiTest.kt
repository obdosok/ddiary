package com.ddiary.ui.shell

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.ddiary.ui.theme.DdiaryTheme
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "en-rUS-w411dp-h891dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ShellScaffoldUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun bottomBarShowsLevelAItemsWith48dpTargetsAndHomeSelected() {
        showScaffold()
        composeRule.onNodeWithText("Home").assertIsDisplayed().assertIsSelected().assertHeightIsAtLeast(48.dp)
        composeRule.onNodeWithText("History").assertIsDisplayed().assertHeightIsAtLeast(48.dp)
        composeRule.onNodeWithText("Settings").assertIsDisplayed().assertHeightIsAtLeast(48.dp)
        composeRule.onNodeWithContentDescription("New entry").assertIsDisplayed().assertHeightIsAtLeast(48.dp)
    }

    @Test
    fun selectingABarItemForwardsItToTheCallback() {
        var selected: BottomBarItem? = null
        showScaffold(onItemSelected = { selected = it })
        composeRule.onNodeWithText("History").performClick()
        composeRule.waitForIdle()
        assertEquals(LevelABottomBarItems.history, selected)
    }

    @Test
    fun addButtonForwardsTheAddCallbackWithoutBeingADestination() {
        var addClicks = 0
        showScaffold(onAddClicked = { addClicks += 1 })
        composeRule.onNodeWithContentDescription("New entry").performClick()
        composeRule.waitForIdle()
        assertEquals(1, addClicks)
    }

    @Test
    fun contentReceivesTheStatusBarAndBottomBarInsetPadding() {
        var captured: PaddingValues? = null
        composeRule.setContent {
            val topInsetPx = with(LocalDensity.current) { 24.dp.roundToPx() }
            DdiaryTheme(darkTheme = false) {
                shellScaffold(
                    bottomBar = BottomBarConfig(
                        selectedItem = LevelABottomBarItems.home,
                        items = LevelABottomBarItems.all,
                        onItemSelected = {},
                        onAddClicked = {},
                    ),
                    contentWindowInsets = WindowInsets(left = 0, top = topInsetPx, right = 0, bottom = 0),
                ) { padding ->
                    captured = padding
                    Box(modifier = Modifier.fillMaxSize().padding(padding)) {
                        Text("Body")
                    }
                }
            }
        }
        composeRule.waitForIdle()
        val padding = requireNotNull(captured)
        assertTrue(padding.calculateTopPadding() >= 24.dp, "top ${padding.calculateTopPadding()}")
        assertTrue(padding.calculateBottomPadding() >= 48.dp, "bottom ${padding.calculateBottomPadding()}")
        composeRule.onNodeWithText("Body").assertIsDisplayed()
    }

    private fun showScaffold(
        onItemSelected: (BottomBarItem) -> Unit = {},
        onAddClicked: () -> Unit = {},
    ) {
        composeRule.setContent {
            DdiaryTheme(darkTheme = false) {
                shellScaffold(
                    bottomBar = BottomBarConfig(
                        selectedItem = LevelABottomBarItems.home,
                        items = LevelABottomBarItems.all,
                        onItemSelected = onItemSelected,
                        onAddClicked = onAddClicked,
                    ),
                ) {
                    Text("Body", modifier = Modifier.padding(it))
                }
            }
        }
        composeRule.waitForIdle()
    }
}
