package com.ddiary.ui.screen.settings

import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.ddiary.ui.screen.home.BackgroundSetupCard
import com.ddiary.ui.screen.home.backgroundSetupCard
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
class BackgroundSectionUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val calls = mutableListOf<String>()
    private val actions = BackgroundActions(
        onEnabledChange = { calls += "enabled=$it" },
        onLockScreenChange = { calls += "lock=$it" },
        onAllowNotifications = { calls += "notifications" },
        onAllowExactTiming = { calls += "exact" },
        onChangeBattery = { calls += "battery" },
        onWatchEnabledChange = { calls += "watch=$it" },
        onWatchPortChange = { calls += "port=$it" },
    )

    private fun show(state: BackgroundUiState) = composeRule.setContent {
        DdiaryTheme(darkTheme = false) { backgroundSection(state, actions) }
    }

    @Test
    fun storeShowsEveryRowWithItsStateActionAndHelper() {
        show(
            BackgroundUiState(
                notificationsAllowed = false,
                exactTimingAllowed = false,
                batteryOptimisationIgnored = false,
            ),
        )

        composeRule.onNodeWithText("Notifications").assertIsDisplayed()
        composeRule.onNodeWithText("Exact timing").assertIsDisplayed()
        composeRule.onNodeWithText("Updates may be late while the phone sleeps").assertIsDisplayed()
        composeRule.onNodeWithText("Optimised").assertIsDisplayed()
        composeRule.onNodeWithText(
            "Some phones also need Autostart turned on for ddiary in the phone's settings",
        ).assertIsDisplayed()
        composeRule.onNodeWithText("Change").assertHeightIsAtLeast(48.dp).performClick()
        assertEquals(listOf("battery"), calls)
    }

    @Test
    fun allowButtonsCallTheirActions() {
        show(BackgroundUiState(notificationsAllowed = false, exactTimingAllowed = false))

        val allow = composeRule.onAllNodesWithText("Allow")
        allow[0].performClick()
        allow[1].performClick()

        assertEquals(listOf("notifications", "exact"), calls)
    }

    @Test
    fun fullHasNoExactTimingRowAndGoodStatesHaveNoActions() {
        show(
            BackgroundUiState(
                notificationsAllowed = true,
                exactTimingAllowed = null,
                batteryOptimisationIgnored = true,
            ),
        )

        composeRule.onNodeWithText("Allowed").assertIsDisplayed()
        composeRule.onNodeWithText("Not optimised").assertIsDisplayed()
        composeRule.onNodeWithText("Exact timing").assertDoesNotExist()
        composeRule.onNodeWithText("Allow").assertDoesNotExist()
        composeRule.onNodeWithText("Change").assertDoesNotExist()
    }

    @Test
    fun switchesReflectTheStateAndReportChanges() {
        show(BackgroundUiState(enabled = true, showOnLockScreen = false))

        composeRule.onNodeWithText("Background updates").assertIsOn().performClick()
        composeRule.onNodeWithText("Show glucose on the lock screen").assertIsOff().performClick()

        assertEquals(listOf("enabled=false", "lock=true"), calls)
    }

    @Test
    fun watchServerRowShowsTheSwitchPortAndStateLine() {
        show(BackgroundUiState(watch = WatchServerSetting(enabled = false)))
        composeRule.onNodeWithText("Watch server").assertIsOff().performClick()
        composeRule.onNodeWithText("Off").assertIsDisplayed()
        composeRule.onNodeWithText("For a watch face that reads 127.0.0.1").assertIsDisplayed()
        composeRule.onNodeWithText("Port").assertDoesNotExist()
        assertEquals(listOf("watch=true"), calls)
    }

    @Test
    fun watchServerStateLineReportsListeningAndBusyPorts() {
        show(BackgroundUiState(watch = WatchServerSetting(true, 29863, WatchServerStatus.LISTENING)))
        composeRule.onNodeWithText("Listening on 29863").assertIsDisplayed()
        composeRule.onNodeWithText("Port").assertIsDisplayed()
    }

    @Test
    fun watchServerBusyPortIsRetried() {
        show(BackgroundUiState(watch = WatchServerSetting(true, 29863, WatchServerStatus.BUSY)))
        composeRule.onNodeWithText("Port 29863 is busy, retrying").assertIsDisplayed()
    }

    @Test
    fun setupCardListsMissingRowsAndReportsItsActions() {
        composeRule.setContent {
            DdiaryTheme(darkTheme = false) {
                backgroundSetupCard(
                    BackgroundSetupCard(
                        rows = listOf(BackgroundRow.NOTIFICATIONS, BackgroundRow.BATTERY),
                        onSetUp = { calls += "setup" },
                        onNotNow = { calls += "later" },
                    ),
                )
            }
        }

        composeRule.onNodeWithText("Keep data current in the background").assertIsDisplayed()
        composeRule.onNodeWithText("Notifications").assertIsDisplayed()
        composeRule.onNodeWithText("Battery optimisation").assertIsDisplayed()
        composeRule.onNodeWithText("Exact timing").assertDoesNotExist()
        composeRule.onNodeWithText("Not now").performClick()
        composeRule.onNodeWithText("Set up").performClick()
        assertEquals(listOf("later", "setup"), calls)
    }
}
