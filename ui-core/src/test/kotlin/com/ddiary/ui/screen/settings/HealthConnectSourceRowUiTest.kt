package com.ddiary.ui.screen.settings

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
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
class HealthConnectSourceRowUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val nowMs = 1_700_000_000_000L
    private val clicks = mutableListOf<String>()
    private val actions = HealthConnectSourceActions(
        onInstall = { clicks += "install" },
        onAllow = { clicks += "allow" },
        onOpenSettings = { clicks += "settings" },
        onRefresh = { clicks += "refresh" },
    )

    @Test
    fun theRowIsHiddenBeforeTheFirstCheck() {
        show(HealthConnectRowState.Checking)
        composeRule.onNodeWithText("Health Connect").assertDoesNotExist()
    }

    @Test
    fun notInstalledOffersInstall() {
        show(HealthConnectRowState.NotInstalled)
        composeRule.onNodeWithText("Health Connect is not installed").assertIsDisplayed()
        composeRule.onNodeWithText("Install").performClick()
        assertEquals(listOf("install"), clicks)
    }

    @Test
    fun needsUpdateOffersUpdateThatOpensTheSameStorePage() {
        show(HealthConnectRowState.NeedsUpdate)
        composeRule.onNodeWithText("Update Health Connect to read activity").assertIsDisplayed()
        composeRule.onNodeWithText("Update").performClick()
        assertEquals(listOf("install"), clicks)
    }

    @Test
    fun accessNeededOffersAllowAndAfterARefusalOpenSettings() {
        show(HealthConnectRowState.AccessNeeded(refused = false))
        composeRule.onNodeWithText("Allow heart rate, steps, exercise and sleep").assertIsDisplayed()
        composeRule.onNodeWithText("Open settings").assertDoesNotExist()
        composeRule.onNodeWithText("Allow").performClick()
        assertEquals(listOf("allow"), clicks)
    }

    @Test
    fun accessNeededForSleepOnlyKeepsRefreshBesideAllow() {
        show(HealthConnectRowState.AccessNeeded(refused = false, canRefresh = true))
        composeRule.onNodeWithText("Allow heart rate, steps, exercise and sleep").assertIsDisplayed()
        composeRule.onNodeWithText("Refresh").performClick()
        composeRule.onNodeWithText("Allow").performClick()
        assertEquals(listOf("refresh", "allow"), clicks)
    }

    @Test
    fun accessNeededForActivityOffersNoRefresh() {
        show(HealthConnectRowState.AccessNeeded(refused = false))
        composeRule.onNodeWithText("Refresh").assertDoesNotExist()
    }

    @Test
    fun afterARefusalOnlyOpenSettingsIsOffered() {
        show(HealthConnectRowState.AccessNeeded(refused = true))
        composeRule.onNodeWithText("Allow").assertDoesNotExist()
        composeRule.onNodeWithText("Open settings").performClick()
        assertEquals(listOf("settings"), clicks)
    }

    @Test
    fun connectedShowsTheLastSyncAgeAndRefresh() {
        show(HealthConnectRowState.Connected(nowMs - 5 * 60_000L))
        composeRule.onNodeWithText("Last sync 5 min ago").assertIsDisplayed()
        composeRule.onNodeWithText("Refresh").performClick()
        assertEquals(listOf("refresh"), clicks)
    }

    @Test
    fun connectedBeforeTheFirstSyncSaysNeverSynced() {
        show(HealthConnectRowState.Connected(null))
        composeRule.onNodeWithText("Never synced").assertIsDisplayed()
    }

    @Test
    fun failedShowsTheErrorUnderTheLastSyncLineAndRefreshRetries() {
        show(HealthConnectRowState.Failed(nowMs - 2 * 60_000L))
        composeRule.onNodeWithText("Last sync 2 min ago").assertIsDisplayed()
        composeRule.onNodeWithText("Couldn't read Health Connect. Try again.").assertIsDisplayed()
        composeRule.onNodeWithText("Refresh").performClick()
        assertEquals(listOf("refresh"), clicks)
    }

    @Test
    fun theSettingsSectionPlacesTheRowAfterTheCompanionRow() {
        composeRule.setContent {
            DdiaryTheme(darkTheme = false) {
                dataSourcesSection(
                    state = DataSourcesUiState(),
                    actions = DataSourcesActions(),
                    healthConnect = HealthConnectSourceUiState(HealthConnectRowState.NotInstalled, nowMs = nowMs),
                    healthConnectActions = actions,
                )
            }
        }
        composeRule.onNodeWithText("Local companion").assertIsDisplayed()
        composeRule.onNodeWithText("Health Connect is not installed").assertIsDisplayed()
    }

    private fun show(row: HealthConnectRowState) {
        composeRule.setContent {
            DdiaryTheme(darkTheme = false) {
                healthConnectSourceRow(
                    state = HealthConnectSourceUiState(row = row, nowMs = nowMs),
                    actions = actions,
                )
            }
        }
    }
}
