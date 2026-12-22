package com.ddiary.app.full

import android.app.Application
import android.nfc.Tag
import com.ddiary.common.LocalOffsetResolver
import com.ddiary.data.AndroidDatabaseFactory
import com.ddiary.data.SqlDelightActivityRepository
import com.ddiary.data.SqlDelightSleepRepository
import com.ddiary.data.SqlDelightBasalScheduleRepository
import com.ddiary.data.SqlDelightGlucoseRepository
import com.ddiary.data.SqlDelightInjectionSiteRepository
import com.ddiary.data.SqlDelightInsulinCatalogRepository
import com.ddiary.data.SqlDelightInsulinRepository
import com.ddiary.data.SqlDelightMealRepository
import com.ddiary.data.SqlDelightSettingsRepository
import com.ddiary.data.db.LevelADatabase
import com.ddiary.diary.DataChangeStream
import com.ddiary.diary.ObserveHomeUseCase
import com.ddiary.diary.ObserveInsulinCatalogUseCase
import com.ddiary.insights.RunGlucoseAlertsUseCase
import com.ddiary.platform.logging.Logging
import com.ddiary.platform.logging.LoggingComponents
import com.ddiary.platform.widget.WidgetDependencies
import com.ddiary.platform.widget.WidgetDependenciesProvider
import com.ddiary.ui.screen.chart.ChartDependencies
import com.ddiary.ui.screen.composer.ComposerDependencies
import com.ddiary.ui.screen.composer.ComposerRepositories
import com.ddiary.ui.screen.history.HistoryDependencies
import com.ddiary.ui.screen.home.HomeDependencies
import com.ddiary.ui.screen.manualglucose.ManualGlucoseDependencies
import com.ddiary.ui.screen.settings.BackgroundSystem
import com.ddiary.ui.time.LocalDateTimeConverter
import java.time.ZoneId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class DdiaryApplication : Application(), WidgetDependenciesProvider {
    private var components: LoggingComponents? = null
    private var manualGlucoseSlice: ManualGlucoseDependencies? = null
    private var composerSlice: ComposerDependencies? = null
    private var homeSlice: HomeDependencies? = null
    private var historySlice: HistoryDependencies? = null
    private var settingsComponents: SettingsSlice? = null
    private var basalComponents: BasalSlice? = null
    private var aiComponents: AiWiring? = null
    private var syncComponents: SyncComponents? = null
    private var localDateTimeConverterComponent: LocalDateTimeConverter? = null
    private var chartComponents: ChartDependencies? = null
    private var offsets: LocalOffsetResolver? = null
    private var widgetComponents: WidgetDependencies? = null
    private var penComponents: PenWiring? = null
    private var levelBComponents: LevelBWiring? = null
    private var cgmDirectComponents: CgmDirectWiring? = null
    private var modelParametersComponents: ModelParametersWiring? = null
    private var tagRouter: NfcTagRouter<Tag>? = null

    val logging: LoggingComponents
        get() = requireNotNull(components) { "Logging components are created in onCreate" }

    val manualGlucose: ManualGlucoseDependencies
        get() = requireNotNull(manualGlucoseSlice) { "The manual glucose slice is created in onCreate" }

    val composer: ComposerDependencies
        get() = requireNotNull(composerSlice) { "The composer slice is created in onCreate" }

    val home: HomeDependencies
        get() = requireNotNull(homeSlice) { "The Home slice is created in onCreate" }

    val history: HistoryDependencies
        get() = requireNotNull(historySlice) { "The History slice is created in onCreate" }

    val settings: SettingsSlice
        get() = requireNotNull(settingsComponents) { "The settings slice is created in onCreate" }

    val basal: BasalSlice
        get() = requireNotNull(basalComponents) { "The basal slice is created in onCreate" }

    internal val ai: AiWiring
        get() = requireNotNull(aiComponents) { "The AI wiring is created in onCreate" }

    val sync: SyncComponents
        get() = requireNotNull(syncComponents) { "The sync slice is created in onCreate" }

    val localDateTimeConverter: LocalDateTimeConverter
        get() = requireNotNull(localDateTimeConverterComponent) {
            "The local date/time converter is created in onCreate"
        }

    val chart: ChartDependencies
        get() = requireNotNull(chartComponents) { "The chart slice is created in onCreate" }

    internal val pen: PenWiring
        get() = requireNotNull(penComponents) { "The pen wiring is created in onCreate" }

    internal val cgmDirect: CgmDirectWiring
        get() = requireNotNull(cgmDirectComponents) { "The Direct CGM wiring is created in onCreate" }

    internal val modelParameters: ModelParametersWiring
        get() = requireNotNull(modelParametersComponents) { "The model parameters wiring is created in onCreate" }

    internal val nfcRouter: NfcTagRouter<Tag>
        get() = requireNotNull(tagRouter) { "The NFC router is created in onCreate" }

    val offsetResolver: LocalOffsetResolver
        get() = requireNotNull(offsets) { "The offset resolver is created in onCreate" }
    val levelB: LevelBWiring
        get() = requireNotNull(levelBComponents) { "The Level B wiring is created in onCreate" }

    /** The change signals of the one database driver, set while the application is created. */
    internal lateinit var dataChanges: DataChangeStream

    /** The glucose alert use case; its acknowledgements arrive from the notification receiver. */
    internal lateinit var glucoseAlerts: RunGlucoseAlertsUseCase

    /** Whether a low alert is posted, for the watch feed; fed by the alert job and the acknowledgements. */
    internal val hypoAlertState = HypoAlertState()

    /** The live forecast job (T09.13); registered with the background service. */
    internal lateinit var forecast: ForecastProvider

    /** The dextrose row of Home and its tablet weight (T10.85); built on first use, after the slices exist. */
    internal val dextrose: DextroseWiring by lazy { dextroseWiring() }

    /** The remembered Forecast chip of the chart (T10.67). */
    internal val forecastOverlaySetting: SharedPreferencesForecastSetting by lazy {
        SharedPreferencesForecastSetting(this)
    }

    /** The Background updates port, set by `installBackground` while the application is created. */
    internal lateinit var backgroundSystem: BackgroundSystem

    override val widgetDependencies: WidgetDependencies
        get() = requireNotNull(widgetComponents) { "The widget wiring is created in onCreate" }

    override fun onCreate() {
        super.onCreate()
        // The :app-full composition root owns the system ports and the only logging wiring; the
        // adapter never builds them, so every wired slice reuses these instances (journal D105, ADR 0007).
        val logging = Logging.create(this, SystemClock(), UuidIdGenerator()).also { components = it }
        // One SQLite driver and repository per process, so every screen action reaches the same
        // database (docs/architecture.md Section 6; ADR 0007).
        val database = openDatabaseWithChanges()
        val glucoseRepository = SqlDelightGlucoseRepository(database, Dispatchers.IO)
        val insulinRepository = SqlDelightInsulinRepository(database, Dispatchers.IO)
        val mealRepository = SqlDelightMealRepository(database, Dispatchers.IO)
        val insulinCatalogRepository = SqlDelightInsulinCatalogRepository(database, Dispatchers.IO)
        val settingsRepository = SqlDelightSettingsRepository(database, Dispatchers.IO)
        val injectionSiteRepository = SqlDelightInjectionSiteRepository(database, Dispatchers.IO)
        val basalScheduleRepository = SqlDelightBasalScheduleRepository(database, Dispatchers.IO)
        val localDateTimeConverter = createLocalDateTimeConverter()
        val localOffsetResolver = SystemZoneLocalOffsetResolver(ZoneId::systemDefault).also { offsets = it }
        manualGlucoseSlice = manualGlucoseDependencies(glucoseRepository, logging, localDateTimeConverter)
        basalComponents = basalSlice(
            repository = basalScheduleRepository,
            insulinRepository = insulinRepository,
            logging = logging,
            offsetResolver = localOffsetResolver,
        )
        homeSlice = HomeDependencies(
            observeHome = ObserveHomeUseCase(glucoseRepository, insulinRepository, mealRepository, logging.clock),
            basalReminder = requireNotNull(basalComponents).basalReminder,
            observeInsulinCatalog = ObserveInsulinCatalogUseCase(insulinCatalogRepository),
            idGenerator = logging.idGenerator,
            logger = logging.logger,
            clock = logging.clock,
            localDateTimeConverter = localDateTimeConverter,
        )
        val activity = SqlDelightActivityRepository(database, logging.clock, Dispatchers.IO)
        val composerRepositories = ComposerRepositories(
            glucoseRepository, insulinRepository, insulinCatalogRepository, injectionSiteRepository, activity,
        )
        val ai = AiWiring(this, settingsRepository, logging, database).also { aiComponents = it }
        val diary = DiaryRepositories(mealRepository, activity, SqlDelightSleepRepository(database, Dispatchers.IO))
        syncComponents = syncSlice(database, composerRepositories, diary, logging, localOffsetResolver)
        val syncScope = requireNotNull(syncComponents).backgroundScope
        startMealSearchKeyBackfill(database, syncScope)
        val photos = mealPhotoSupport(this, startMealPhotoStore(this, database, logging, syncScope), logging)
        historySlice = historyDependencies(
            repositories = composerRepositories,
            mealRepository = mealRepository,
            logging = logging,
            photoThumbnails = photos.thumbnails,
        )
        composerSlice = composerDependencies(
            database, composerRepositories, mealRepository, logging, localDateTimeConverter,
        ).copy(mealAi = ai.mealSupport, mealPhotos = photos, mealBarcode = mealBarcodeSupport(this))
        chartComponents = chartSlice(
            composerRepositories, diary, settingsRepository, logging, localDateTimeConverter,
        )
        wireSettings(
            settingsRepository, injectionSiteRepository, insulinCatalogRepository, insulinRepository, logging,
        )
        levelBComponents = levelBWiring(this, logging, glucoseRepository)
        penComponents = penWiring(this, database, settingsRepository, insulinCatalogRepository, localOffsetResolver)
        wireLevelF(logging, glucoseRepository, insulinRepository, mealRepository, insulinCatalogRepository)
        wireWidget(logging, glucoseRepository, mealRepository, insulinRepository, settingsRepository)
    }

    private fun wireWidget(
        logging: LoggingComponents,
        glucose: SqlDelightGlucoseRepository,
        meals: SqlDelightMealRepository,
        insulin: SqlDelightInsulinRepository,
        settings: SqlDelightSettingsRepository,
    ) {
        widgetComponents = widgetWiring(this, WidgetRepositories(glucose, meals, insulin, settings), logging)
    }

    /** The Level F slices: the direct sensor first, because the model reuses its Level F database. */
    private fun wireLevelF(
        logging: LoggingComponents,
        glucoseRepository: SqlDelightGlucoseRepository,
        insulinRepository: SqlDelightInsulinRepository,
        mealRepository: SqlDelightMealRepository,
        insulinCatalogRepository: SqlDelightInsulinCatalogRepository,
    ) {
        wireDirectCgm(logging, glucoseRepository, offsetResolver)
        val reads = DiaryReads(insulinRepository, mealRepository, glucoseRepository)
        wireModelParameters(logging, reads, insulinCatalogRepository, offsetResolver)
        forecast = forecastProvider(
            logging, glucoseRepository, mealRepository, insulinRepository, cgmDirect.levelFDatabase,
        )
    }

    private fun wireDirectCgm(
        logging: LoggingComponents,
        glucoseRepository: SqlDelightGlucoseRepository,
        offsets: LocalOffsetResolver,
    ) {
        val inputs = CgmDirectInputs(logging, composer.glucoseEntryService, glucoseRepository, offsets)
        val cgm = cgmDirectWiring(this, inputs).also { cgmDirectComponents = it }
        tagRouter = fullNfcRouter(cgm.tagReader, pen.reader, logging.clock)
    }

    private fun wireModelParameters(
        logging: LoggingComponents,
        reads: DiaryReads,
        insulinCatalogRepository: SqlDelightInsulinCatalogRepository,
        offsets: LocalOffsetResolver,
    ) {
        val inputs = ModelParametersInputs(logging, cgmDirect.levelFDatabase, reads, insulinCatalogRepository, offsets)
        modelParametersComponents = modelParametersWiring(inputs)
    }

    private fun wireSettings(
        settingsRepository: SqlDelightSettingsRepository,
        injectionSiteRepository: SqlDelightInjectionSiteRepository,
        insulinCatalogRepository: SqlDelightInsulinCatalogRepository,
        insulinRepository: SqlDelightInsulinRepository,
        logging: LoggingComponents,
    ) {
        settingsComponents = settingsSlice(
            repository = settingsRepository,
            siteRepository = injectionSiteRepository,
            catalogRepository = insulinCatalogRepository,
            insulinRepository = insulinRepository,
            logging = logging,
        )
    }

    /** Opens the one Level A database and keeps its change signals for the forecast and the alerts. */
    private fun openDatabaseWithChanges(): LevelADatabase {
        val databaseWithChanges = AndroidDatabaseFactory(this).createWithChangeStream()
        dataChanges = databaseWithChanges.changeStream
        return databaseWithChanges.database
    }

    private fun createLocalDateTimeConverter(): LocalDateTimeConverter =
        SystemZoneLocalDateTimeConverter(ZoneId::systemDefault).also { localDateTimeConverterComponent = it }

    private fun startMealSearchKeyBackfill(database: LevelADatabase, scope: CoroutineScope) {
        scope.launch(Dispatchers.IO) {
            AndroidDatabaseFactory(this@DdiaryApplication).backfillMealSearchKeys(database, Dispatchers.IO)
        }
    }
}
