package com.ddiary.ui.screen.settings

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.ddiary.ui.theme.DdiaryTheme
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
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
class DataSourcesSectionUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun connectedStatusShowsTheSyncedTimeAndAge() {
        val syncedAt = localMs(2026, 12, 14, 13, 20)
        showSection(
            DataSourcesUiState(
                status = LocalCompanionStatus.Connected(syncedAt, LocalTime.of(13, 20)),
                nowMs = syncedAt + 2 * 60_000L,
            ),
        )
        composeRule.onNodeWithText("Local companion").assertIsDisplayed()
        composeRule.onNodeWithText("Connected · synced 13:20, 2 min ago").assertIsDisplayed()
    }

    @Test
    fun notRespondingStatusShowsTheLastSyncAge() {
        val syncedAt = localMs(2026, 12, 14, 9, 0)
        showSection(
            DataSourcesUiState(
                status = LocalCompanionStatus.NotResponding(syncedAt),
                nowMs = syncedAt + 3 * 3_600_000L,
            ),
        )
        composeRule.onNodeWithText("Not responding · last sync 3 h ago").assertIsDisplayed()
    }

    @Test
    fun neverSyncedStatusShowsTheOpenCompanionLine() {
        showSection(DataSourcesUiState(status = LocalCompanionStatus.NeverSynced))
        composeRule.onNodeWithText("Not synced yet · open the companion app").assertIsDisplayed()
    }

    @Test
    fun newInstallationShowsReviewInsteadOfRefresh() {
        showSection(DataSourcesUiState(status = LocalCompanionStatus.NewInstallation))
        composeRule.onNodeWithText("New installation found · needs your confirmation").assertIsDisplayed()
        composeRule.onNodeWithText("Review")
            .assertIsDisplayed()
            .assertHasClickAction()
            .assertHeightIsAtLeast(48.dp)
        composeRule.onNodeWithText("Refresh").assertDoesNotExist()
    }

    @Test
    fun refreshButtonCallsOnRefreshAndShowsProgressWhileSyncing() {
        var refreshes = 0
        showSection(
            DataSourcesUiState(status = LocalCompanionStatus.NeverSynced, isSyncing = true),
            DataSourcesActions(onRefresh = { refreshes += 1 }),
        )
        composeRule.onNodeWithText("Refresh")
            .assertIsDisplayed()
            .assertHasClickAction()
            .assertHeightIsAtLeast(48.dp)
            .performClick()
        assertEquals(1, refreshes)
        composeRule.onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.ProgressBarRangeInfo))
            .assertIsDisplayed()
    }

    @Test
    fun reviewButtonCallsOnReview() {
        var reviews = 0
        showSection(
            DataSourcesUiState(status = LocalCompanionStatus.NewInstallation),
            DataSourcesActions(onReview = { reviews += 1 }),
        )
        composeRule.onNodeWithText("Review").performClick()
        assertEquals(1, reviews)
    }

    @Test
    fun laterSourcesRowShowsLaterAndIsNotClickable() {
        var refreshes = 0
        showSection(
            DataSourcesUiState(),
            DataSourcesActions(onRefresh = { refreshes += 1 }),
        )
        composeRule.onNodeWithText("Nightscout, xDrip+, Health Connect")
            .assertIsDisplayed()
            .assertHasNoClickAction()
        composeRule.onNodeWithText("Later")
            .assertIsDisplayed()
            .assertHasNoClickAction()
        composeRule.onNodeWithText("Later").performClick()
        assertEquals(0, refreshes)
    }

    @Test
    fun dialogShowsBothButtonsAndRoutesNotNowAndImport() {
        var notNow = 0
        var imports = 0
        composeRule.setContent {
            DdiaryTheme(darkTheme = false) {
                newSourceInstallationDialog(
                    onNotNow = { notNow += 1 },
                    onImport = { imports += 1 },
                )
            }
        }
        composeRule.onNodeWithText("New companion installation").assertIsDisplayed()
        composeRule.onNodeWithText(
            "The companion app was reinstalled or its data was reset. " +
                "Import records from the new installation? Records already in the diary stay.",
        ).assertIsDisplayed()
        composeRule.onNodeWithText("Not now")
            .assertIsDisplayed()
            .assertHasClickAction()
            .assertHeightIsAtLeast(48.dp)
            .performClick()
        assertEquals(1, notNow)
        assertEquals(0, imports)
        composeRule.onNodeWithText("Import")
            .assertIsDisplayed()
            .assertHasClickAction()
            .assertHeightIsAtLeast(48.dp)
            .performClick()
        assertEquals(1, imports)
    }

    @Test
    fun theDataSourcesSectionScreenHasTheHeadingAndTheCompanionStatus() {
        val syncedAt = localMs(2026, 12, 14, 13, 20)
        composeRule.setContent {
            DdiaryTheme(darkTheme = false) {
                settingsScreen(
                    state = SettingsUiState(
                        dataSources = DataSourcesUiState(
                            status = LocalCompanionStatus.Connected(syncedAt, LocalTime.of(13, 20)),
                            nowMs = syncedAt + 2 * 60_000L,
                        ),
                    ),
                    actions = SettingsActions(onDisplayUnitSelected = {}),
                    route = SettingsRoute.DATA_SOURCES,
                    appInfo = SettingsAppInfo(
                        language = SettingsLanguage("English"),
                        about = SettingsAbout(appName = "ddiary", versionText = "0.1.0"),
                    ),
                    contentPadding = PaddingValues(),
                )
            }
        }
        composeRule.onNodeWithText("Data sources")
            .assertIsDisplayed()
            .assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
        composeRule.onNodeWithText("Connected · synced 13:20, 2 min ago").assertIsDisplayed()
    }

    private fun showSection(state: DataSourcesUiState, actions: DataSourcesActions = DataSourcesActions()) {
        composeRule.setContent {
            DdiaryTheme(darkTheme = false) {
                dataSourcesSection(state = state, actions = actions)
            }
        }
    }

    private fun localMs(year: Int, month: Int, day: Int, hour: Int, minute: Int): Long =
        LocalDateTime.of(year, month, day, hour, minute)
            .atZone(ZoneId.systemDefault())
            .toInstant()
            .toEpochMilli()
}
