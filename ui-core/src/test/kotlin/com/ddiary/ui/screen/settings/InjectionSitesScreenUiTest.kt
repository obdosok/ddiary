package com.ddiary.ui.screen.settings

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.ddiary.diary.InjectionSiteOption
import com.ddiary.domain.insulin.InjectionSite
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
class InjectionSitesScreenUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun listsBuiltInsThenCustomSitesWithLocalizedLabels() {
        showScreen(state = InjectionSitesUiState(sites = sites()))

        composeRule.onNodeWithText("Injection sites").assertIsDisplayed()
        composeRule.onNodeWithText("Abdomen").assertIsDisplayed().assertHasNoClickAction()
        composeRule.onNodeWithText("Thigh").assertIsDisplayed().assertHasNoClickAction()
        composeRule.onNodeWithText("Arm").assertIsDisplayed().assertHasNoClickAction()
        composeRule.onNodeWithText("Lipodystrophy zone")
            .assertIsDisplayed()
            .assertHeightIsAtLeast(48.dp)
    }

    @Test
    fun addSiteOpensTheAddFormAndCustomRowsOpenRename() {
        var addClicks = 0
        val edits = mutableListOf<String>()
        showScreen(
            state = InjectionSitesUiState(sites = sites()),
            actions = InjectionSitesActions(
                onAddClick = { addClicks += 1 },
                onSiteClick = { edits += it },
            ),
        )

        composeRule.onNodeWithText("Add site")
            .assertIsDisplayed()
            .assertHasClickAction()
            .assertHeightIsAtLeast(48.dp)
            .performClick()
        assertEquals(1, addClicks)

        composeRule.onNodeWithText("Abdomen").assertHasNoClickAction()
        composeRule.onNodeWithText("Lipodystrophy zone")
            .assertHasClickAction()
            .performClick()
        assertEquals(listOf("site-1"), edits)
    }

    @Test
    fun defaultPickerShowsNotSetAndVisibleSitesAndSelectsOne() {
        val selected = mutableListOf<InjectionSite?>()
        var dismissals = 0
        composeRule.setContent {
            var state by remember { mutableStateOf(InjectionSitesUiState(sites = sites())) }
            DdiaryTheme(darkTheme = false) {
                injectionSitesScreen(
                    state = state,
                    actions = InjectionSitesActions(
                        onDefaultRowClick = { state = state.copy(defaultPickerVisible = true) },
                        onDefaultSelected = { selected += it },
                        onDefaultDismiss = {
                            dismissals += 1
                            state = state.copy(defaultPickerVisible = false)
                        },
                    ),
                    contentPadding = PaddingValues(),
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Default site for NFC pen imports")
            .assertIsDisplayed()
            .assertHasClickAction()
            .performClick()
        composeRule.waitForIdle()
        composeRule.onAllNodesWithText("Not set").assertCountEquals(2)
        composeRule.onAllNodesWithText("Abdomen").assertCountEquals(2)
        composeRule.onAllNodesWithText("Lipodystrophy zone")[1].assertHasClickAction().performClick()
        composeRule.waitForIdle()

        assertEquals(listOf<InjectionSite?>(InjectionSite("site-1")), selected)
        assertEquals(0, dismissals)
    }

    @Test
    fun showsTheSelectedDefaultSiteName() {
        showScreen(state = InjectionSitesUiState(sites = sites(), defaultSite = InjectionSite.ABDOMEN))
        composeRule.onNodeWithText("Default site for NFC pen imports")
            .assertIsDisplayed()
            .assert(androidx.compose.ui.test.hasText("Abdomen"))
    }

    @Test
    fun showsNotSetWhenNoDefaultExists() {
        showScreen(state = InjectionSitesUiState(sites = sites()))
        composeRule.onNodeWithText("Default site for NFC pen imports")
            .assertIsDisplayed()
            .assert(androidx.compose.ui.test.hasText("Not set"))
    }

    @Test
    fun aFailedDefaultWriteShowsTheSettingErrorBanner() {
        showScreen(state = InjectionSitesUiState(sites = sites(), saveError = true))
        composeRule.onNodeWithText("Couldn't save the setting.").assertIsDisplayed()
    }

    private fun showScreen(
        state: InjectionSitesUiState,
        actions: InjectionSitesActions = InjectionSitesActions(),
    ) {
        composeRule.setContent {
            DdiaryTheme(darkTheme = false) {
                injectionSitesScreen(
                    state = state,
                    actions = actions,
                    contentPadding = PaddingValues(),
                )
            }
        }
        composeRule.waitForIdle()
    }

    private fun sites(): List<InjectionSiteOption> = listOf(
        InjectionSiteOption(InjectionSite.ABDOMEN, null, isBuiltIn = true, isHidden = false),
        InjectionSiteOption(InjectionSite.THIGH, null, isBuiltIn = true, isHidden = false),
        InjectionSiteOption(InjectionSite.ARM, null, isBuiltIn = true, isHidden = false),
        InjectionSiteOption(InjectionSite("site-1"), "Lipodystrophy zone", isBuiltIn = false, isHidden = false),
    )
}
