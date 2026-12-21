package com.ddiary.app.full

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.lifecycle.ViewModelProvider
import com.ddiary.common.Clock
import com.ddiary.common.IdGenerator
import com.ddiary.common.LocalOffsetResolver
import com.ddiary.common.LogRecord
import com.ddiary.common.Logger
import com.ddiary.diary.AddCustomInsulinUseCase
import com.ddiary.diary.AddCustomSiteUseCase
import com.ddiary.diary.BasalReminderUseCase
import com.ddiary.diary.BasalSchedule
import com.ddiary.diary.BasalScheduleRepository
import com.ddiary.diary.CustomInjectionSite
import com.ddiary.diary.EditCustomInsulinUseCase
import com.ddiary.diary.GlucoseImportWrite
import com.ddiary.diary.GlucoseImportWriteResult
import com.ddiary.diary.GlucoseReading
import com.ddiary.diary.GlucoseRepository
import com.ddiary.diary.GlucoseSample
import com.ddiary.diary.HideCustomInsulinUseCase
import com.ddiary.diary.HideCustomSiteUseCase
import com.ddiary.diary.HistorySearchFilter
import com.ddiary.diary.InjectionSiteRepository
import com.ddiary.diary.InsulinCatalogRepository
import com.ddiary.diary.InsulinImportWrite
import com.ddiary.diary.InsulinImportWriteResult
import com.ddiary.diary.InsulinRecord
import com.ddiary.diary.InsulinRepository
import com.ddiary.diary.ObserveBasalScheduleUseCase
import com.ddiary.diary.ObserveActivityWindowUseCase
import com.ddiary.diary.ObserveChartWindowUseCase
import com.ddiary.diary.ObserveDefaultInjectionSiteUseCase
import com.ddiary.diary.ObserveDisplayUnitUseCase
import com.ddiary.diary.ObserveHistoryUseCase
import com.ddiary.diary.ObserveHomeUseCase
import com.ddiary.diary.ObserveInjectionSitesUseCase
import com.ddiary.diary.ObserveInsulinCatalogUseCase
import com.ddiary.diary.RenameCustomSiteUseCase
import com.ddiary.diary.RepeatMealUseCase
import com.ddiary.diary.ResolveDefaultInsulinUseCase
import com.ddiary.diary.SaveBasalScheduleUseCase
import com.ddiary.diary.SetDefaultInjectionSiteUseCase
import com.ddiary.diary.AiSettings
import com.ddiary.diary.SettingsRepository
import com.ddiary.diary.SuggestMealsUseCase
import com.ddiary.diary.SuggestQuickMealsUseCase
import com.ddiary.diary.SyncResult
import com.ddiary.diary.SyncStatus
import com.ddiary.diary.UpdateDisplayUnitUseCase
import com.ddiary.domain.EventTime
import com.ddiary.domain.SourceId
import com.ddiary.domain.glucose.DisplayUnit
import com.ddiary.domain.glucose.GlucosePlausibilityStatus
import com.ddiary.domain.glucose.GlucoseValue
import com.ddiary.domain.insulin.InjectionSite
import com.ddiary.domain.insulin.InsulinCatalogEntry
import com.ddiary.domain.insulin.InsulinCategory
import com.ddiary.domain.insulin.InsulinUnits
import com.ddiary.domain.meal.EmptyFoodDefaultsSource
import com.ddiary.insights.ObserveGlucoseTrendUseCase
import com.ddiary.insights.ObserveLatestRangeStatusUseCase
import com.ddiary.insights.ObserveTargetRangeUseCase
import com.ddiary.insights.ObserveTimeInRangeUseCase
import com.ddiary.insights.UpdateTargetRangeUseCase
import com.ddiary.platform.logging.LoggingComponents
import com.ddiary.ui.extension.ChartSlots
import com.ddiary.ui.full.settings.TargetRangeViewModel
import com.ddiary.ui.screen.chart.ChartDependencies
import com.ddiary.ui.screen.chart.ChartViewModel
import com.ddiary.ui.screen.chart.chartViewModelFactory
import com.ddiary.ui.screen.composer.ComposerRepositories
import com.ddiary.ui.screen.composer.ComposerTab
import com.ddiary.ui.screen.composer.ComposerViewModel
import com.ddiary.ui.screen.composer.composerViewModelFactory
import com.ddiary.ui.screen.history.HistoryDependencies
import com.ddiary.ui.screen.history.HistoryViewModel
import com.ddiary.ui.screen.history.historyViewModelFactory
import com.ddiary.ui.screen.home.HomeDependencies
import com.ddiary.ui.screen.home.HomeViewModel
import com.ddiary.ui.screen.home.createChartDisplay
import com.ddiary.ui.screen.home.homeViewModelFactory
import com.ddiary.ui.screen.manualglucose.ManualGlucoseTime
import com.ddiary.ui.screen.settings.BasalScheduleViewModel
import com.ddiary.ui.screen.settings.DataSourcesViewModel
import com.ddiary.ui.screen.settings.InjectionSitesViewModel
import com.ddiary.ui.screen.settings.InsulinCatalogViewModel
import com.ddiary.ui.screen.settings.InsulinEditViewModel
import com.ddiary.ui.screen.settings.SettingsDependencies
import com.ddiary.ui.screen.settings.SettingsViewModel
import com.ddiary.ui.screen.settings.SiteEditViewModel
import com.ddiary.ui.screen.settings.basalScheduleViewModelFactory
import com.ddiary.ui.screen.settings.injectionSitesViewModelFactory
import com.ddiary.ui.screen.settings.insulinCatalogViewModelFactory
import com.ddiary.ui.screen.settings.insulinEditViewModelFactory
import com.ddiary.ui.screen.settings.settingsViewModelFactory
import com.ddiary.ui.screen.settings.siteEditViewModelFactory
import com.ddiary.ui.theme.DdiaryTheme
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "en-rUS-w411dp-h891dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ChartEditorNavigationTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun showOnChartFromHistoryOpensHomeFocusedOnTheRecord() {
        val fixture = showAppShell()
        composeRule.onNodeWithText("History").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Fingerstick").performClick()
        composeRule.waitUntil(5_000) { fixture.composer.state.value.editingRecordId == "reading-1" }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Show on chart").performClick()
        composeRule.waitForIdle()

        assertFalse(fixture.composer.state.value.isOpen)
        assertEquals(ShellDestination.HOME, fixture.shell.destination.value)
        val viewport = assertNotNull(fixture.chart.state.value.viewport)
        assertEquals(NOW_MS - 5 * HOUR_MS, (viewport.startUtcMs + viewport.endUtcMs) / 2)
        assertFalse(fixture.chart.state.value.followingNow)
    }

    @Test
    fun markerTapOnTheHomeChartOpensTheFingerstickEditorAndClosingReturnsHome() {
        val fixture = showAppShell()
        composeRule.onNodeWithContentDescription("Fingerstick 124", substring = true).performClick()
        composeRule.waitUntil(5_000) { fixture.composer.state.value.editingRecordId == "reading-1" }
        composeRule.waitForIdle()

        assertTrue(fixture.composer.state.value.isOpen)
        assertEquals(ComposerTab.GLUCOSE, fixture.composer.state.value.selectedTab)
        assertEquals("124", fixture.composer.state.value.glucose.valueText)
        composeRule.onNodeWithText("Cancel").performClick()
        composeRule.waitForIdle()

        assertFalse(fixture.composer.state.value.isOpen)
        assertEquals(ShellDestination.HOME, fixture.shell.destination.value)
        composeRule.onNodeWithContentDescription("Fingerstick 124", substring = true).assertExists()
    }

    @Test
    fun markerTapOnTheFullscreenChartOpensTheInsulinEditorAndClosingReturnsToFullscreen() {
        val fixture = showAppShell()
        composeRule.onNodeWithContentDescription("Full screen").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription("Bolus 4 units", substring = true).performClick()
        composeRule.waitUntil(5_000) { fixture.composer.state.value.editingRecordId == "insulin-1" }
        composeRule.waitForIdle()

        assertTrue(fixture.composer.state.value.isOpen)
        assertEquals(ComposerTab.INSULIN, fixture.composer.state.value.selectedTab)
        assertEquals("4", fixture.composer.state.value.insulin.doseText)
        composeRule.onNodeWithText("Cancel").performClick()
        composeRule.waitForIdle()

        assertFalse(fixture.composer.state.value.isOpen)
        assertTrue(fixture.chart.state.value.navigation.fullscreen)
        assertEquals(ShellDestination.HOME, fixture.shell.destination.value)
        composeRule.onNodeWithText("Settings").assertDoesNotExist()
    }

    @Test
    fun deletingARecordFromTheFullscreenEditorShowsTheDeletedSnackbarWhileFullscreen() {
        val fixture = showAppShell()
        composeRule.onNodeWithContentDescription("Full screen").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription("Bolus 4 units", substring = true).performClick()
        composeRule.waitUntil(5_000) { fixture.composer.state.value.editingRecordId == "insulin-1" }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Delete").performClick()
        composeRule.waitForIdle()
        composeRule.onNode(
            hasText("Delete") and hasAnyAncestor(hasAnyDescendant(hasText("Delete record?"))),
        ).performClick()

        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText("Record deleted").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("Record deleted").assertIsDisplayed()
        composeRule.onNodeWithText("Undo").assertIsDisplayed()
        assertTrue(fixture.chart.state.value.navigation.fullscreen)
        assertEquals(ShellDestination.HOME, fixture.shell.destination.value)
        composeRule.onNodeWithText("Settings").assertDoesNotExist()
    }

    @Test
    fun showOnChartFromTheFullscreenEditorClosesFullscreenAndFocusesHome() {
        val fixture = showAppShell()
        composeRule.onNodeWithContentDescription("Full screen").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription("Bolus 4 units", substring = true).performClick()
        composeRule.waitUntil(5_000) { fixture.composer.state.value.editingRecordId == "insulin-1" }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Show on chart").performClick()
        composeRule.waitForIdle()

        assertFalse(fixture.composer.state.value.isOpen)
        assertFalse(fixture.chart.state.value.navigation.fullscreen)
        assertEquals(ShellDestination.HOME, fixture.shell.destination.value)
        val viewport = assertNotNull(fixture.chart.state.value.viewport)
        assertEquals(NOW_MS - 4 * HOUR_MS, (viewport.startUtcMs + viewport.endUtcMs) / 2)
    }

    private fun showAppShell(): Fixture {
        val deps = ShellTestDeps()
        val home = homeViewModel(deps)
        val history = historyViewModel(deps)
        val composer = composerViewModel(deps)
        val chart = ChartDestination(
            viewModel = chartViewModel(deps),
            display = createChartDisplay(
                deps.resources,
                deps.locale,
                DisplayUnit.MG_DL,
                deps.clock,
            ) { 0 },
            slots = ChartSlots(),
        )
        val settings = settingsViewModel(deps)
        val catalog = insulinCatalogViewModel(deps)
        val edit = insulinEditViewModel(deps)
        val sites = injectionSitesViewModel(deps)
        val siteEdit = siteEditViewModel(deps)
        val basalSchedule = basalScheduleViewModel(deps)
        val targetRange = targetRangeViewModel(deps)
        val dataSources = dataSourcesViewModel(deps)
        composeRule.setContent {
            DdiaryTheme(darkTheme = false) {
                appShell(
                    home,
                    history,
                    composer,
                    ShellDestinations(
                        chart,
                        testAnalyticsFactory(deps.clock, deps.logger, deps.idGenerator),
                        DisplayUnit.MG_DL,
                    ),
                    SettingsViewModels(
                        settings, catalog, edit, sites, siteEdit, basalSchedule, dataSources, targetRange,
                        notSetUpAiSettingsViewModel(deps.settings, deps.idGenerator, deps.clock, deps.logger),
                        settledBackgroundSettingsViewModel(deps.clock),
                        emptyErrorLogViewModel(deps.idGenerator, deps.clock, deps.logger),
                        emptyNfcPensViewModel(deps.catalog, deps.settings, deps.idGenerator, deps.clock, deps.logger),
                        alertSettingsHost(deps.idGenerator, deps.clock, deps.logger),
                    ),
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.waitUntil(5_000) { history.state.value.days.isNotEmpty() }
        composeRule.waitUntil(5_000) { chart.viewModel.state.value.navigation.loadedRange != null }
        composeRule.waitForIdle()
        val shell: ShellViewModel = ViewModelProvider(composeRule.activity)[ShellViewModel::class.java]
        return Fixture(history, shell, chart.viewModel, composer)
    }

    private fun dataSourcesViewModel(deps: ShellTestDeps): DataSourcesViewModel = DataSourcesViewModel(
        syncLocalCompanion = { SyncResult.Failed },
        observeSyncStatus = { flowOf<SyncStatus?>(null) },
        confirmNewSourceInstallation = { _, _ -> },
        idGenerator = deps.idGenerator,
        time = ManualGlucoseTime(deps.clock, deps.converter),
        logger = deps.logger,
    )

    private fun chartViewModel(deps: ShellTestDeps): ChartViewModel = ViewModelProvider(
        composeRule.activity,
        chartViewModelFactory(
            ChartDependencies(
                observeChartWindow = ObserveChartWindowUseCase(deps.glucose, deps.insulin, deps.meal),
                glucoseRepository = deps.glucose,
                observeDisplayUnit = ObserveDisplayUnitUseCase(deps.settings),
                observeActivityWindow = ObserveActivityWindowUseCase(EmptyActivityRepository()),
                idGenerator = deps.idGenerator,
                logger = deps.logger,
                clock = deps.clock,
                localDateTimeConverter = deps.converter,
            ),
        ),
    )[ChartViewModel::class.java]

    private fun homeViewModel(deps: ShellTestDeps): HomeViewModel = ViewModelProvider(
        composeRule.activity,
        homeViewModelFactory(
            deps.resources,
            HomeDependencies(
                observeHome = ObserveHomeUseCase(deps.glucose, deps.insulin, deps.meal, deps.clock),
                basalReminder = BasalReminderUseCase(deps.basal, deps.insulin, deps.clock, UtcOffsetResolver),
                observeInsulinCatalog = ObserveInsulinCatalogUseCase(deps.catalog),
                idGenerator = deps.idGenerator,
                logger = deps.logger,
                clock = deps.clock,
                localDateTimeConverter = deps.converter,
            ),
            deps.locale,
            DisplayUnit.MG_DL,
        ),
    )[HomeViewModel::class.java]

    private fun historyViewModel(deps: ShellTestDeps): HistoryViewModel = ViewModelProvider(
        composeRule.activity,
        historyViewModelFactory(
            deps.resources,
            HistoryDependencies(
                observeHistory = ObserveHistoryUseCase(
                    deps.glucose, deps.insulin, deps.meal, EmptyActivityRepository(), deps.clock,
                ),
                observeInsulinCatalog = ObserveInsulinCatalogUseCase(deps.catalog),
                observeInjectionSites = ObserveInjectionSitesUseCase(deps.sites),
                idGenerator = deps.idGenerator,
                logger = deps.logger,
                clock = deps.clock,
            ),
            deps.locale,
            DisplayUnit.MG_DL,
        ),
    )[HistoryViewModel::class.java]

    private fun composerViewModel(deps: ShellTestDeps): ComposerViewModel {
        val logging = LoggingComponents(logger = deps.logger, clock = deps.clock, idGenerator = deps.idGenerator)
        return ViewModelProvider(
            composeRule.activity,
            composerViewModelFactory(
                deps.resources,
                composerDependencies(
                    ComposerRepositories(
                        deps.glucose, deps.insulin, deps.catalog, deps.sites, EmptyActivityRepository(),
                    ),
                    deps.meal,
                    MealUseCases(
                        favouritesUseCase(deps.favourites, deps.meal, logging),
                        SuggestMealsUseCase(deps.meal, EmptyFoodDefaultsSource, Dispatchers.Unconfined) { "en" },
                        RepeatMealUseCase(logging.clock),
                        SuggestQuickMealsUseCase(deps.favourites, deps.meal, logging.clock),
                    ),
                    logging,
                    deps.converter,
                ),
                deps.locale,
                DisplayUnit.MG_DL,
            ),
        )[ComposerViewModel::class.java]
    }

    private fun settingsViewModel(deps: ShellTestDeps): SettingsViewModel = ViewModelProvider(
        composeRule.activity,
        settingsViewModelFactory(settingsDependencies(deps)),
    )[SettingsViewModel::class.java]

    private fun insulinCatalogViewModel(deps: ShellTestDeps): InsulinCatalogViewModel = ViewModelProvider(
        composeRule.activity,
        insulinCatalogViewModelFactory(settingsDependencies(deps)),
    )[InsulinCatalogViewModel::class.java]

    private fun insulinEditViewModel(deps: ShellTestDeps): InsulinEditViewModel = ViewModelProvider(
        composeRule.activity,
        insulinEditViewModelFactory(settingsDependencies(deps)),
    )[InsulinEditViewModel::class.java]

    private fun injectionSitesViewModel(deps: ShellTestDeps): InjectionSitesViewModel = ViewModelProvider(
        composeRule.activity,
        injectionSitesViewModelFactory(settingsDependencies(deps)),
    )[InjectionSitesViewModel::class.java]

    private fun siteEditViewModel(deps: ShellTestDeps): SiteEditViewModel = ViewModelProvider(
        composeRule.activity,
        siteEditViewModelFactory(settingsDependencies(deps)),
    )[SiteEditViewModel::class.java]

    private fun basalScheduleViewModel(deps: ShellTestDeps): BasalScheduleViewModel = ViewModelProvider(
        composeRule.activity,
        basalScheduleViewModelFactory(settingsDependencies(deps), deps.locale),
    )[BasalScheduleViewModel::class.java]

    private fun targetRangeViewModel(deps: ShellTestDeps): TargetRangeViewModel {
        val store = FakeLevelBSettingsStore()
        val target = ObserveTargetRangeUseCase(store)
        val wiring = LevelBWiring(
            observeTargetRange = target,
            observeLatestRangeStatus = ObserveLatestRangeStatusUseCase(FakeGlucoseRepository(), target, deps.clock),
            observeGlucoseTrend = ObserveGlucoseTrendUseCase(FakeGlucoseRepository(), deps.clock),
            observeTimeInRange = ObserveTimeInRangeUseCase(FakeGlucoseRepository(), target, deps.clock),
            updateTargetRange = UpdateTargetRangeUseCase(store, deps.clock, deps.logger),
            observePeriodMetrics = testPeriodMetrics(FakeGlucoseRepository(), store, target, deps.clock),
            idGenerator = deps.idGenerator,
            clock = deps.clock,
            logger = deps.logger,
        )
        return ViewModelProvider(
            composeRule.activity,
            wiring.targetRangeViewModelFactory(deps.resources, deps.locale),
        )[TargetRangeViewModel::class.java]
    }

    private fun settingsDependencies(deps: ShellTestDeps) = SettingsDependencies(
        observeDisplayUnit = ObserveDisplayUnitUseCase(deps.settings),
        updateDisplayUnit = UpdateDisplayUnitUseCase(deps.settings, deps.clock, deps.logger),
        observeInsulinCatalog = ObserveInsulinCatalogUseCase(deps.catalog),
        idGenerator = deps.idGenerator,
        addCustomInsulin = AddCustomInsulinUseCase(deps.catalog, deps.idGenerator, deps.clock, deps.logger),
        editCustomInsulin = EditCustomInsulinUseCase(
            deps.catalog,
            deps.insulin,
            deps.clock,
            deps.logger,
        ),
        hideCustomInsulin = HideCustomInsulinUseCase(deps.catalog, deps.clock, deps.logger),
        observeInjectionSites = ObserveInjectionSitesUseCase(deps.sites),
        observeDefaultInjectionSite = ObserveDefaultInjectionSiteUseCase(deps.settings),
        setDefaultInjectionSite = SetDefaultInjectionSiteUseCase(
            deps.sites,
            deps.settings,
            deps.clock,
            deps.logger,
        ),
        addCustomSite = AddCustomSiteUseCase(deps.sites, deps.idGenerator, deps.clock, deps.logger),
        renameCustomSite = RenameCustomSiteUseCase(deps.sites, deps.clock, deps.logger),
        hideCustomSite = HideCustomSiteUseCase(deps.sites, deps.clock, deps.logger),
        observeBasalSchedule = ObserveBasalScheduleUseCase(deps.basal),
        saveBasalSchedule = SaveBasalScheduleUseCase(deps.basal, deps.clock, deps.logger),
        resolveDefaultInsulin = ResolveDefaultInsulinUseCase(deps.catalog, deps.insulin),
    )

    private data class Fixture(
        val history: HistoryViewModel,
        val shell: ShellViewModel,
        val chart: ChartViewModel,
        val composer: ComposerViewModel,
    )

    private class FakeBasalScheduleRepository : BasalScheduleRepository {
        private val schedule = MutableStateFlow<BasalSchedule?>(null)

        override fun observeSchedule(): Flow<BasalSchedule?> = schedule

        override suspend fun save(schedule: BasalSchedule?) {
            this.schedule.value = schedule
        }
    }

    private object UtcOffsetResolver : LocalOffsetResolver {
        override fun offsetSecondsAt(utcEpochMs: Long): Int = 0
    }

    private class ShellTestDeps {
        val resources = RuntimeEnvironment.getApplication().resources
        val locale = Locale.ENGLISH
        val clock = FixedClock()
        val idGenerator = SequentialIdGenerator()
        val logger = SilentLogger()
        val glucose = FakeGlucoseRepository()
        val insulin = FakeInsulinRepository()
        val meal = ShellFakeMealRepository()
        val favourites = FakeFavouriteRepository()
        val catalog = FakeCatalogRepository()
        val settings = FakeSettingsRepository()
        val sites = FakeSiteRepository()
        val basal = FakeBasalScheduleRepository()
        val converter = SystemZoneLocalDateTimeConverter { ZoneOffset.UTC }
    }

    private companion object {
        val NOW_MS: Long = LocalDateTime.of(2026, 12, 14, 15, 0).toInstant(ZoneOffset.UTC).toEpochMilli()
        const val HOUR_MS: Long = 60 * 60 * 1_000
    }

    private class FixedClock : Clock {
        override fun nowUtcEpochMs(): Long = NOW_MS

        override fun currentUtcOffsetSeconds(): Int = 0
    }

    private class SequentialIdGenerator : IdGenerator {
        private var issued = 0

        override fun nextId(): String = "id-${++issued}"
    }

    private class SilentLogger : Logger {
        override fun log(record: LogRecord) = Unit
    }

    private class FakeGlucoseRepository : GlucoseRepository {
        private val readings = MutableStateFlow(
            listOf(
                GlucoseReading(
                    id = "reading-1",
                    value = GlucoseValue.fromMgDl(124.0),
                    status = GlucosePlausibilityStatus.OK,
                    eventTime = EventTime(NOW_MS - 5 * HOUR_MS, 0),
                    source = SourceId.MANUAL,
                    externalId = null,
                    updatedAtMs = NOW_MS,
                ),
            ),
        )

        override suspend fun save(reading: GlucoseReading) = Unit

        override suspend fun importBatch(writes: List<GlucoseImportWrite>): GlucoseImportWriteResult =
            GlucoseImportWriteResult(written = 0, ignored = 0)

        override suspend fun findActiveById(id: String): GlucoseReading? =
            readings.value.lastOrNull { it.id == id }

        override suspend fun update(reading: GlucoseReading) {
            readings.value = readings.value.map { if (it.id == reading.id) reading else it }
        }

        override suspend fun softDelete(id: String, deletedAtMs: Long): Boolean = false

        override suspend fun restore(id: String): Boolean = false

        override suspend fun readAutomaticSamplesBetween(
            fromUtcEpochMs: Long,
            toUtcEpochMs: Long,
        ): List<GlucoseSample> = readings.value.automaticSamplesBetween(fromUtcEpochMs, toUtcEpochMs)

        override fun observeReadings(): Flow<List<GlucoseReading>> = readings

        override fun observeAuditReadings(): Flow<List<GlucoseReading>> = readings

        override fun observeReadingsFrom(fromUtcEpochMs: Long): Flow<List<GlucoseReading>> =
            readings.map { list -> list.filter { it.eventTime.utcEpochMs >= fromUtcEpochMs } }

        override fun observeManualReadingsFrom(fromUtcEpochMs: Long): Flow<List<GlucoseReading>> =
            readings.map { list ->
                list.filter {
                    it.source == SourceId.MANUAL &&
                        it.status != GlucosePlausibilityStatus.IMPLAUSIBLE &&
                        it.eventTime.utcEpochMs >= fromUtcEpochMs
                }.sortedWith(compareBy<GlucoseReading> { it.eventTime.utcEpochMs }.thenBy { it.id })
            }

        override fun observeReadingsBetween(
            fromUtcEpochMs: Long,
            toUtcEpochMs: Long,
        ): Flow<List<GlucoseReading>> =
            readings.map { list ->
                list.filter {
                    it.status != GlucosePlausibilityStatus.IMPLAUSIBLE &&
                        it.eventTime.utcEpochMs >= fromUtcEpochMs &&
                        it.eventTime.utcEpochMs < toUtcEpochMs
                }
            }

        override fun observeLatestReading(): Flow<GlucoseReading?> =
            readings.map { list ->
                list.filter { it.status != GlucosePlausibilityStatus.IMPLAUSIBLE }
                    .maxWithOrNull(compareBy<GlucoseReading> { it.eventTime.utcEpochMs }.thenBy { it.id })
            }

        override fun observeLatestManualReadings(limit: Long): Flow<List<GlucoseReading>> =
            readings.map { list ->
                list.filter {
                    it.source == SourceId.MANUAL && it.status != GlucosePlausibilityStatus.IMPLAUSIBLE
                }
                    .sortedWith(
                        compareByDescending<GlucoseReading> { it.eventTime.utcEpochMs }.thenByDescending { it.id },
                    )
                    .take(limit.toInt())
            }

        override fun observeHasReadingsBefore(source: SourceId?, utcEpochMs: Long): Flow<Boolean> =
            readings.map { list ->
                list.any {
                    it.status != GlucosePlausibilityStatus.IMPLAUSIBLE &&
                        (source == null || it.source == source) &&
                        it.eventTime.utcEpochMs < utcEpochMs
                }
            }

        override fun observeSearchReadings(
            source: SourceId,
            filter: HistorySearchFilter,
        ): Flow<List<GlucoseReading>> =
            if (!filter.matchGlucose) {
                flowOf(emptyList())
            } else {
                readings.map { list ->
                    list.filter { it.source == source && it.status != GlucosePlausibilityStatus.IMPLAUSIBLE }
                }
            }
    }

    private class FakeInsulinRepository : InsulinRepository {
        private val records = MutableStateFlow(
            listOf(
                InsulinRecord(
                    id = "insulin-1",
                    insulinId = "fiasp",
                    category = InsulinCategory.BOLUS,
                    dose = InsulinUnits(4.0),
                    eventTime = EventTime(NOW_MS - 4 * HOUR_MS, 0),
                    injectionSite = null,
                    injectionSide = null,
                    isAirShot = false,
                    source = SourceId.MANUAL,
                    externalId = null,
                    updatedAtMs = NOW_MS,
                ),
            ),
        )

        override suspend fun save(record: InsulinRecord) {
            records.value = records.value + record
        }

        override suspend fun findActiveById(id: String): InsulinRecord? =
            records.value.lastOrNull { it.id == id }

        override suspend fun update(record: InsulinRecord) {
            records.value = records.value.map { if (it.id == record.id) record else it }
        }

        override suspend fun softDelete(id: String, deletedAtMs: Long): Boolean {
            if (records.value.none { it.id == id }) return false
            records.value = records.value.filterNot { it.id == id }
            return true
        }

        override suspend fun restore(id: String): Boolean = false

        override fun observeVisibleDoses(): Flow<List<InsulinRecord>> = records

        override fun observeDosesFrom(fromUtcEpochMs: Long): Flow<List<InsulinRecord>> =
            records.map { list -> list.filter { it.eventTime.utcEpochMs >= fromUtcEpochMs } }

        override fun observeLatestVisibleBolusDose(): Flow<InsulinRecord?> =
            records.map { list ->
                list.filter { !it.isAirShot && it.category == InsulinCategory.BOLUS }
                    .maxWithOrNull(compareBy<InsulinRecord> { it.eventTime.utcEpochMs }.thenBy { it.id })
            }

        override fun observeLatestVisibleDoses(limit: Long): Flow<List<InsulinRecord>> =
            records.map { list ->
                list.filter { !it.isAirShot }
                    .sortedWith(
                        compareByDescending<InsulinRecord> { it.eventTime.utcEpochMs }.thenByDescending { it.id },
                    )
                    .take(limit.toInt())
            }

        override fun observeVisibleDosesSince(fromUtcEpochMs: Long): Flow<List<InsulinRecord>> =
            records.map { list ->
                list.filter { !it.isAirShot && it.eventTime.utcEpochMs >= fromUtcEpochMs }
                    .sortedWith(compareBy<InsulinRecord> { it.eventTime.utcEpochMs }.thenBy { it.id })
            }

        override fun observeDosesBetween(
            fromUtcEpochMs: Long,
            toUtcEpochMs: Long,
        ): Flow<List<InsulinRecord>> =
            records.map { list ->
                list.filter {
                    it.eventTime.utcEpochMs >= fromUtcEpochMs && it.eventTime.utcEpochMs < toUtcEpochMs
                }.sortedWith(compareBy<InsulinRecord> { it.eventTime.utcEpochMs }.thenBy { it.id })
            }

        override suspend fun importBatch(writes: List<InsulinImportWrite>): InsulinImportWriteResult =
            InsulinImportWriteResult(written = 0, ignored = 0)

        override fun observeHasDosesBefore(utcEpochMs: Long): Flow<Boolean> =
            records.map { list -> list.any { it.eventTime.utcEpochMs < utcEpochMs } }

        override fun observeSearchDoses(filter: HistorySearchFilter): Flow<List<InsulinRecord>> =
            flowOf(emptyList())

        override suspend fun findDuplicateInWindow(
            category: InsulinCategory,
            dose: InsulinUnits,
            fromUtcEpochMs: Long,
            toUtcEpochMs: Long,
            anchorUtcEpochMs: Long,
        ): InsulinRecord? = null

        override suspend fun latestInsulinIdOf(category: InsulinCategory): String? = null

        override suspend fun isInsulinUsed(insulinId: String): Boolean = false
    }

    private class FakeCatalogRepository : InsulinCatalogRepository {
        private val entries = MutableStateFlow(
            listOf(
                InsulinCatalogEntry(
                    id = "fiasp",
                    name = "Fiasp",
                    category = InsulinCategory.BOLUS,
                    onset = null,
                    peak = null,
                    totalDuration = null,
                    isBuiltIn = true,
                ),
            ),
        )

        override fun observeEntries(): Flow<List<InsulinCatalogEntry>> = entries

        override suspend fun insertCustom(entry: InsulinCatalogEntry) = unsupported()

        override suspend fun updateCustom(entry: InsulinCatalogEntry, changeCategory: Boolean) = unsupported()

        override suspend fun setHidden(id: String, hidden: Boolean) = unsupported()

        private fun unsupported(): Nothing = error("Catalog writes are not used in the shell test")
    }

    private class FakeSiteRepository : InjectionSiteRepository {
        private val sites = MutableStateFlow<List<CustomInjectionSite>>(emptyList())

        override fun observeSites(): Flow<List<CustomInjectionSite>> = sites

        override suspend fun insertCustom(site: CustomInjectionSite) {
            sites.value = sites.value + site
        }

        override suspend fun renameCustom(id: String, name: String) {
            sites.value = sites.value.map { if (it.id == id) it.copy(name = name) else it }
        }

        override suspend fun setHidden(id: String, hidden: Boolean) {
            sites.value = sites.value.map { if (it.id == id) it.copy(isHidden = hidden) else it }
        }
    }

    private class FakeSettingsRepository : SettingsRepository {
        private val unit = MutableStateFlow(DisplayUnit.MG_DL)

        override fun observeDisplayUnit(): Flow<DisplayUnit> = unit

        override suspend fun setDisplayUnit(unit: DisplayUnit) {
            this.unit.value = unit
        }

        private val defaultSite = MutableStateFlow<InjectionSite?>(null)

        override fun observeDefaultInjectionSite(): Flow<InjectionSite?> = defaultSite

        override suspend fun setDefaultInjectionSite(site: InjectionSite?) {
            defaultSite.value = site
        }

        private val aiSettings = MutableStateFlow(AiSettings())

        override fun observeAiSettings(): Flow<AiSettings> = aiSettings

        override suspend fun setAiProvider(provider: String?, baseUrl: String?, model: String?) {
            aiSettings.value = aiSettings.value.copy(provider = provider, baseUrl = baseUrl, model = model)
        }

        override suspend fun setAiConsent(host: String, atMs: Long) {
            aiSettings.value = aiSettings.value.copy(consentHost = host, consentAtMs = atMs)
        }

        override suspend fun clearAiConsent() {
            aiSettings.value = aiSettings.value.copy(consentHost = null, consentAtMs = null)
        }

        private val airShotWindow = MutableStateFlow(2)

        override fun observeAirShotWindowMinutes(): Flow<Int> = airShotWindow

        override suspend fun setAirShotWindowMinutes(minutes: Int) {
            airShotWindow.value = minutes
        }
    }
}
