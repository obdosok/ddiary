package com.ddiary.app.store

import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.text.AnnotatedString
import androidx.lifecycle.ViewModelProvider
import com.ddiary.common.Clock
import com.ddiary.common.IdGenerator
import com.ddiary.common.LocalOffsetResolver
import com.ddiary.common.LogRecord
import com.ddiary.common.Logger
import com.ddiary.diary.AddCustomInsulinUseCase
import com.ddiary.diary.BasalReminderUseCase
import com.ddiary.diary.BasalSchedule
import com.ddiary.diary.BasalScheduleRepository
import com.ddiary.diary.EditCustomInsulinUseCase
import com.ddiary.diary.GlucoseReading
import com.ddiary.diary.GlucoseRepository
import com.ddiary.diary.HideCustomInsulinUseCase
import com.ddiary.diary.HistorySearchFilter
import com.ddiary.diary.InsulinCatalogRepository
import com.ddiary.diary.InsulinRecord
import com.ddiary.diary.InsulinRepository
import com.ddiary.diary.ObserveBasalScheduleUseCase
import com.ddiary.diary.ObserveDisplayUnitUseCase
import com.ddiary.diary.ObserveHistoryUseCase
import com.ddiary.diary.ObserveHomeUseCase
import com.ddiary.diary.ObserveInsulinCatalogUseCase
import com.ddiary.diary.ResolveDefaultInsulinUseCase
import com.ddiary.diary.SaveBasalScheduleUseCase
import com.ddiary.diary.SettingsRepository
import com.ddiary.diary.UpdateDisplayUnitUseCase
import com.ddiary.domain.EventTime
import com.ddiary.domain.SourceId
import com.ddiary.domain.glucose.DisplayUnit
import com.ddiary.domain.glucose.GlucosePlausibilityStatus
import com.ddiary.domain.glucose.GlucoseValue
import com.ddiary.domain.insulin.InsulinCatalogEntry
import com.ddiary.domain.insulin.InsulinCategory
import com.ddiary.domain.insulin.InsulinUnits
import com.ddiary.platform.logging.LoggingComponents
import com.ddiary.ui.screen.composer.ComposerViewModel
import com.ddiary.ui.screen.composer.composerViewModelFactory
import com.ddiary.ui.screen.history.HistoryDependencies
import com.ddiary.ui.screen.history.HistoryViewModel
import com.ddiary.ui.screen.history.historyViewModelFactory
import com.ddiary.ui.screen.home.HomeDependencies
import com.ddiary.ui.screen.home.HomeViewModel
import com.ddiary.ui.screen.home.homeViewModelFactory
import com.ddiary.ui.screen.settings.BasalScheduleViewModel
import com.ddiary.ui.screen.settings.InsulinCatalogViewModel
import com.ddiary.ui.screen.settings.InsulinEditViewModel
import com.ddiary.ui.screen.settings.SettingsDependencies
import com.ddiary.ui.screen.settings.SettingsViewModel
import com.ddiary.ui.screen.settings.basalScheduleViewModelFactory
import com.ddiary.ui.screen.settings.insulinCatalogViewModelFactory
import com.ddiary.ui.screen.settings.insulinEditViewModelFactory
import com.ddiary.ui.screen.settings.settingsViewModelFactory
import com.ddiary.ui.theme.DdiaryTheme
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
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
import com.ddiary.domain.insulin.InjectionSite

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "en-rUS-w411dp-h891dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AppShellSearchTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun backFromHistoryClearsTheSearch() {
        val fixture = openHistoryWithSearch("fiasp")

        composeRule.runOnUiThread {
            composeRule.activity.onBackPressedDispatcher.onBackPressed()
        }
        composeRule.waitForIdle()

        assertEquals(ShellDestination.HOME, fixture.shell.destination.value)
        assertEquals("", fixture.history.state.value.searchQuery)
        composeRule.onNodeWithText("History").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription("Search history")
            .assert(
                SemanticsMatcher.expectValue(
                    SemanticsProperties.EditableText,
                    AnnotatedString(""),
                ),
            )
    }

    @Test
    fun switchingBottomBarTabsKeepsTheSearch() {
        val fixture = openHistoryWithSearch("fiasp")

        composeRule.onNodeWithText("Home").performClick()
        composeRule.waitForIdle()
        assertEquals(ShellDestination.HOME, fixture.shell.destination.value)

        composeRule.onNodeWithText("History").performClick()
        composeRule.waitForIdle()
        assertEquals(ShellDestination.HISTORY, fixture.shell.destination.value)
        assertEquals("fiasp", fixture.history.state.value.searchQuery)
        composeRule.onNodeWithContentDescription("Search history").assertTextContains("fiasp")
    }

    @Test
    fun addInsulinFormNavigationAndDirtyBackReturnToCatalog() {
        showAppShell()
        composeRule.onNodeWithText("Settings").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Catalog").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Add insulin").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Name").assertIsDisplayed()

        composeRule.runOnUiThread {
            composeRule.activity.onBackPressedDispatcher.onBackPressed()
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Add insulin").assertIsDisplayed()
        composeRule.onNodeWithText("Name").assertDoesNotExist()

        composeRule.onNodeWithText("Add insulin").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Name").performTextInput("Draft")
        composeRule.runOnUiThread {
            composeRule.activity.onBackPressedDispatcher.onBackPressed()
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Discard changes?").assertIsDisplayed()
        composeRule.onNodeWithText("Discard").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Add insulin").assertIsDisplayed()
        composeRule.onNodeWithText("Discard changes?").assertDoesNotExist()
    }

    @Test
    fun basalScheduleNavigationBackAndDirtyBackReturnToSettings() {
        showAppShell()
        composeRule.onNodeWithText("Settings").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Basal schedule").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("1× a day").assertIsDisplayed()

        composeRule.runOnUiThread {
            composeRule.activity.onBackPressedDispatcher.onBackPressed()
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Glucose units").assertIsDisplayed()
        composeRule.onNodeWithText("1× a day").assertDoesNotExist()

        composeRule.onNodeWithText("Basal schedule").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("1× a day").performClick()
        composeRule.waitForIdle()
        composeRule.runOnUiThread {
            composeRule.activity.onBackPressedDispatcher.onBackPressed()
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Discard changes?").assertIsDisplayed()
        composeRule.onNodeWithText("Discard").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Glucose units").assertIsDisplayed()
        composeRule.onNodeWithText("Discard changes?").assertDoesNotExist()
    }

    private fun openHistoryWithSearch(query: String): Fixture {
        val fixture = showAppShell()
        composeRule.onNodeWithText("History").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription("Search history").performTextInput(query)
        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription("Search history").assertTextContains(query)
        return fixture
    }

    private fun showAppShell(): Fixture {
        val deps = ShellTestDeps()
        val home = homeViewModel(deps)
        val history = historyViewModel(deps)
        val composer = composerViewModel(deps)
        val settings = settingsViewModel(deps)
        val catalog = insulinCatalogViewModel(deps)
        val edit = insulinEditViewModel(deps)
        val basalSchedule = basalScheduleViewModel(deps)
        val shell = ShellViewModel()
        composeRule.setContent {
            DdiaryTheme(darkTheme = false) {
                appShell(
                    home,
                    history,
                    composer,
                    SettingsViewModels(settings, catalog, edit, basalSchedule),
                    shell,
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.waitUntil(5_000) { history.state.value.days.isNotEmpty() }
        composeRule.waitForIdle()
        return Fixture(history, shell)
    }

    private fun homeViewModel(deps: ShellTestDeps): HomeViewModel = ViewModelProvider(
        composeRule.activity,
        homeViewModelFactory(
            deps.resources,
            HomeDependencies(
                observeHome = ObserveHomeUseCase(deps.glucose, deps.insulin, deps.clock),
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
                observeHistory = ObserveHistoryUseCase(deps.glucose, deps.insulin, deps.clock),
                observeInsulinCatalog = ObserveInsulinCatalogUseCase(deps.catalog),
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
                composerDependencies(deps.glucose, deps.insulin, deps.catalog, logging, deps.converter),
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

    private fun basalScheduleViewModel(deps: ShellTestDeps): BasalScheduleViewModel = ViewModelProvider(
        composeRule.activity,
        basalScheduleViewModelFactory(settingsDependencies(deps), deps.locale),
    )[BasalScheduleViewModel::class.java]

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
        observeBasalSchedule = ObserveBasalScheduleUseCase(deps.basal),
        saveBasalSchedule = SaveBasalScheduleUseCase(deps.basal, deps.clock, deps.logger),
        resolveDefaultInsulin = ResolveDefaultInsulinUseCase(deps.catalog, deps.insulin),
    )

    private data class Fixture(val history: HistoryViewModel, val shell: ShellViewModel)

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
        val catalog = FakeCatalogRepository()
        val settings = FakeSettingsRepository()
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
                    eventTime = EventTime(NOW_MS - 6 * HOUR_MS, 0),
                    source = SourceId.MANUAL,
                    externalId = null,
                    updatedAtMs = NOW_MS,
                ),
            ),
        )

        override suspend fun save(reading: GlucoseReading) = Unit

        override suspend fun findActiveById(id: String): GlucoseReading? = null

        override suspend fun update(reading: GlucoseReading) = Unit

        override suspend fun softDelete(id: String, deletedAtMs: Long): Boolean = false

        override suspend fun restore(id: String): Boolean = false

        override fun observeReadings(): Flow<List<GlucoseReading>> = readings

        override fun observeAuditReadings(): Flow<List<GlucoseReading>> = readings

        override fun observeReadingsFrom(fromUtcEpochMs: Long): Flow<List<GlucoseReading>> =
            readings.map { list -> list.filter { it.eventTime.utcEpochMs >= fromUtcEpochMs } }

        override fun observeHasReadingsBefore(source: SourceId, utcEpochMs: Long): Flow<Boolean> =
            readings.map { list -> list.any { it.source == source && it.eventTime.utcEpochMs < utcEpochMs } }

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
        override suspend fun save(record: InsulinRecord) = Unit

        override suspend fun findActiveById(id: String): InsulinRecord? = null

        override suspend fun update(record: InsulinRecord) = Unit

        override suspend fun softDelete(id: String, deletedAtMs: Long): Boolean = false

        override suspend fun restore(id: String): Boolean = false

        override fun observeVisibleDoses(): Flow<List<InsulinRecord>> = flowOf(emptyList())

        override fun observeDosesFrom(fromUtcEpochMs: Long): Flow<List<InsulinRecord>> = flowOf(emptyList())

        override fun observeHasDosesBefore(utcEpochMs: Long): Flow<Boolean> = flowOf(false)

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
    }
}
