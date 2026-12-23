package com.ddiary.app.full

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.ddiary.common.Clock
import com.ddiary.common.IdGenerator
import com.ddiary.common.LogRecord
import com.ddiary.common.Logger
import com.ddiary.diary.GlucoseRepository
import com.ddiary.diary.GlucoseSample
import com.ddiary.domain.glucose.DisplayUnit
import com.ddiary.domain.glucose.GlucosePlausibilityStatus
import com.ddiary.domain.glucose.GlucoseValue
import com.ddiary.insights.LevelBSettingsStore
import com.ddiary.insights.ObserveGlucoseTrendUseCase
import com.ddiary.insights.ObserveLatestRangeStatusUseCase
import com.ddiary.insights.ObservePeriodMetricsUseCase
import com.ddiary.insights.ObserveTargetRangeUseCase
import com.ddiary.insights.ObserveTimeInRangeUseCase
import com.ddiary.insights.UpdateTargetRangeUseCase
import com.ddiary.ui.full.analytics.DailyBalanceModel
import com.ddiary.ui.full.analytics.DailyBalancePort
import com.ddiary.ui.full.analytics.DailyBalanceViewModel
import com.ddiary.ui.shell.BottomBarConfig
import com.ddiary.ui.shell.shellScaffold
import com.ddiary.ui.theme.DdiaryTheme
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

internal fun testPeriodMetrics(
    glucose: GlucoseRepository,
    store: LevelBSettingsStore,
    target: ObserveTargetRangeUseCase,
    clock: Clock,
) = ObservePeriodMetricsUseCase(glucose, store, target, clock, Dispatchers.Unconfined)

/** The daily-balance card without a carb factor, for shells whose subject is something else. */
internal fun testDailyBalanceFactory(
    clock: Clock,
    logger: Logger,
    idGenerator: IdGenerator,
): ViewModelProvider.Factory = viewModelFactory {
    initializer {
        val port = object : DailyBalancePort {
            override suspend fun load(): DailyBalanceModel = DailyBalanceModel.NoCarbFactor
        }
        DailyBalanceViewModel(port, idGenerator, clock, logger)
    }
}

internal fun testAnalyticsFactory(
    clock: Clock,
    logger: Logger,
    idGenerator: IdGenerator,
    glucose: GlucoseRepository = AppShellFakeGlucoseRepository(),
): ViewModelProvider.Factory {
    val store = FakeLevelBSettingsStore()
    val target = ObserveTargetRangeUseCase(store)
    return LevelBWiring(
        observeTargetRange = target,
        updateTargetRange = UpdateTargetRangeUseCase(store, clock, logger),
        observeLatestRangeStatus = ObserveLatestRangeStatusUseCase(glucose, target, clock),
        observeGlucoseTrend = ObserveGlucoseTrendUseCase(glucose, clock),
        observeTimeInRange = ObserveTimeInRangeUseCase(glucose, target, clock),
        observePeriodMetrics = testPeriodMetrics(glucose, store, target, clock),
        idGenerator = idGenerator,
        clock = clock,
        logger = logger,
    ).analyticsViewModelFactory()
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "en-rUS-w411dp-h891dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AnalyticsShellTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val clock = object : Clock {
        override fun nowUtcEpochMs(): Long = NOW_MS

        override fun currentUtcOffsetSeconds(): Int = 0
    }
    private val logger = object : Logger {
        override fun log(record: LogRecord) = Unit
    }
    private val ids = object : IdGenerator {
        private var issued = 0

        override fun nextId(): String = "id-${++issued}"
    }

    @Test
    fun barOrdersHomeHistoryAddAnalyticsSettings() {
        showShell()

        val lefts = listOf("Home", "History", null, "Analytics", "Settings").map { label ->
            val node = if (label == null) {
                composeRule.onNodeWithContentDescription("New entry")
            } else {
                composeRule.onNodeWithText(label)
            }
            node.fetchSemanticsNode().boundsInRoot.left
        }

        assertEquals(lefts.sorted(), lefts)
        assertEquals(5, lefts.toSet().size)
    }

    @Test
    fun selectingAnalyticsShowsTheScreenAndBackReturnsHome() {
        showShell()
        composeRule.onAllNodesWithText("Analytics").assertCountEquals(1)

        composeRule.onNodeWithText("Analytics").performClick()
        composeRule.waitForIdle()

        composeRule.onAllNodesWithText("Analytics").assertCountEquals(2)
        val shell = ViewModelProvider(composeRule.activity)[ShellViewModel::class.java]
        assertEquals(ShellDestination.ANALYTICS, shell.destination.value)

        composeRule.runOnUiThread { assertTrue(shell.onBack()) }
        composeRule.waitForIdle()

        assertEquals(ShellDestination.HOME, shell.destination.value)
        composeRule.onAllNodesWithText("Analytics").assertCountEquals(1)
    }

    @Test
    fun analyticsContentShowsTheBandsTitleInTheGivenUnit() {
        val samples = (1..SAMPLE_COUNT).map {
            GlucoseSample(NOW_MS - it * SAMPLE_STEP_MS, 0, GlucoseValue.fromMgDl(120.0), GlucosePlausibilityStatus.OK)
        }
        val glucose = object : GlucoseRepository by AppShellFakeGlucoseRepository() {
            override suspend fun readAutomaticSamplesBetween(
                fromUtcEpochMs: Long,
                toUtcEpochMs: Long,
            ): List<GlucoseSample> = samples
        }
        val factory = testAnalyticsFactory(clock, logger, ids, glucose)
        val balance = testDailyBalanceFactory(clock, logger, ids)
        composeRule.setContent {
            DdiaryTheme(darkTheme = false) { analyticsContent(factory, balance, DisplayUnit.MMOL_L, PaddingValues()) }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Time in ranges, mmol/L").assertExists()
    }

    private fun showShell() {
        val factory = testAnalyticsFactory(clock, logger, ids)
        val balance = testDailyBalanceFactory(clock, logger, ids)
        composeRule.setContent {
            DdiaryTheme(darkTheme = false) {
                val shell: ShellViewModel = viewModel()
                val destination = shell.destination.collectAsStateWithLifecycle().value
                shellScaffold(
                    bottomBar = BottomBarConfig(
                        selectedItem = destination.barItem,
                        items = ShellDestination.entries.map { it.barItem },
                        onItemSelected = { item ->
                            ShellDestination.entries.firstOrNull { it.barItem == item }
                                ?.let(shell::onDestinationSelected)
                        },
                        onAddClicked = {},
                    ),
                ) { padding ->
                    if (destination == ShellDestination.ANALYTICS) {
                        analyticsContent(factory, balance, DisplayUnit.MG_DL, padding)
                    } else {
                        analyticsHomePlaceholder(padding)
                    }
                }
            }
        }
        composeRule.waitForIdle()
    }

    private companion object {
        const val NOW_MS: Long = 1_765_724_400_000L
        const val SAMPLE_COUNT = 20
        const val SAMPLE_STEP_MS: Long = 300_000L
    }
}

@Composable
private fun analyticsHomePlaceholder(padding: PaddingValues) {
    Box(Modifier.padding(padding))
}
