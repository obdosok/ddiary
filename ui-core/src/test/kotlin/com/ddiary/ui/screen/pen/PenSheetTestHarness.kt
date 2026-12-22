package com.ddiary.ui.screen.pen

import com.ddiary.diary.DeleteRecordUseCase
import com.ddiary.diary.InsulinEntryService
import com.ddiary.diary.InsulinImportWrite
import com.ddiary.diary.InsulinImportWriteResult
import com.ddiary.diary.InsulinRecord
import com.ddiary.diary.InsulinRepository
import com.ddiary.diary.ObserveDefaultInjectionSiteUseCase
import com.ddiary.diary.ObserveInjectionSitesUseCase
import com.ddiary.diary.ObserveInsulinCatalogUseCase
import com.ddiary.diary.PenImportPorts
import com.ddiary.diary.PenRegistry
import com.ddiary.diary.PenScanImporter
import com.ddiary.diary.RememberPenUseCase
import com.ddiary.diary.RememberedPen
import com.ddiary.diary.ResolveDefaultInsulinUseCase
import com.ddiary.diary.ToggleAirShotUseCase
import com.ddiary.diary.UndoPenImportUseCase
import com.ddiary.domain.EventTime
import com.ddiary.domain.SourceId
import com.ddiary.domain.insulin.InsulinCatalogEntry
import com.ddiary.domain.insulin.InsulinCategory
import com.ddiary.domain.insulin.InsulinUnits
import com.ddiary.domain.insulin.PenDoseReading
import com.ddiary.domain.insulin.PenScan
import com.ddiary.ui.format.InsulinDoseFormatter
import com.ddiary.ui.screen.composer.FakeInsulinCatalogRepository
import com.ddiary.ui.screen.composer.FakeInsulinRepository
import com.ddiary.ui.screen.composer.FakeMealRepository
import com.ddiary.ui.screen.composer.FakeSiteRepository
import com.ddiary.ui.screen.composer.FIASP
import com.ddiary.ui.screen.composer.catalogEntry
import com.ddiary.ui.screen.composer.insulinCatalog
import com.ddiary.ui.screen.manualglucose.FakeClock
import com.ddiary.ui.screen.manualglucose.FakeGlucoseRepository
import com.ddiary.ui.screen.manualglucose.FakeIdGenerator
import com.ddiary.ui.screen.manualglucose.FakeLogger
import com.ddiary.ui.screen.settings.SettingsFakeRepository
import java.util.Locale
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher

internal const val NOW_MS = 1_800_000_000_000L
private const val MINUTE_MS = 60_000L
internal const val PEN_SERIAL = "SN-123456"

internal fun penReading(minutesAgo: Long, units: Double, relative: Long = minutesAgo): PenDoseReading =
    PenDoseReading(
        relativeSeconds = relative,
        units = InsulinUnits(units),
        eventTime = EventTime(NOW_MS - minutesAgo * MINUTE_MS, 0),
    )

internal fun penScan(vararg readings: PenDoseReading): PenScan =
    PenScan(model = "NovoPen 6", serial = PEN_SERIAL, readings = readings.toList())

/** Delegates to the composer fake, but keeps what `importBatch` writes so the importer's follow-up read sees it. */
internal class PenFakeInsulinRepository(
    val base: FakeInsulinRepository = FakeInsulinRepository(),
) : InsulinRepository by base {
    val imported = mutableListOf<InsulinRecord>()
    var importFailure: Throwable? = null
    private var seeded: List<InsulinRecord> = emptyList()
    var updateGate: CompletableDeferred<Unit>? = null

    override suspend fun update(record: InsulinRecord) {
        updateGate?.await()
        base.update(record)
    }

    fun seed(records: List<InsulinRecord>) {
        seeded = records
        base.emitDoses(seeded + imported)
    }

    override suspend fun importBatch(writes: List<InsulinImportWrite>): InsulinImportWriteResult {
        importFailure?.let { throw it }
        val records = writes.filterIsInstance<InsulinImportWrite.Active>().map { it.record }
        imported += records
        base.emitDoses(seeded + imported)
        return InsulinImportWriteResult(written = records.size, ignored = 0)
    }
}

internal class PenFakeRegistry(initial: List<RememberedPen> = emptyList()) : PenRegistry {
    val remembered = mutableListOf<RememberedPen>()
    var failure: Throwable? = null
    var rememberGate: CompletableDeferred<Unit>? = null
    private val pens = MutableStateFlow(initial.associateBy { it.serial })

    override fun observePens(): Flow<List<RememberedPen>> = error("not used by the pen sheet")

    override suspend fun find(serial: String): RememberedPen? {
        failure?.let { throw it }
        return pens.value[serial]
    }

    override suspend fun remember(pen: RememberedPen) {
        rememberGate?.await()
        failure?.let { throw it }
        remembered += pen
        pens.value = pens.value + (pen.serial to pen)
    }

    override suspend fun changeInsulin(serial: String, insulinId: String) = error("not used by the pen sheet")

    override suspend fun forget(serial: String) = error("not used by the pen sheet")

    override suspend fun markRead(serial: String, utcMs: Long) = Unit

    override suspend fun newestStoredCounters(): Map<String, Long> = emptyMap()
}

@OptIn(ExperimentalCoroutinesApi::class)
internal class PenSheetHarness(
    catalog: List<InsulinCatalogEntry> = insulinCatalog() + hiddenBolus(),
    pens: List<RememberedPen> = emptyList(),
) {
    val scope = TestScope(UnconfinedTestDispatcher())
    val insulin = PenFakeInsulinRepository()
    val registry = PenFakeRegistry(pens)
    val logger = FakeLogger()
    val idGenerator = FakeIdGenerator()
    val clock = FakeClock(NOW_MS)
    val settings = SettingsFakeRepository()
    private val catalogRepository = FakeInsulinCatalogRepository(catalog)
    private val entryService = InsulinEntryService(
        repository = insulin,
        catalogRepository = catalogRepository,
        resolveDefaultInsulin = ResolveDefaultInsulinUseCase(catalogRepository, insulin),
        clock = clock,
        idGenerator = idGenerator,
        logger = logger,
    )
    val controller = PenSheetController(
        dependencies = PenSheetDependencies(
            importer = PenScanImporter(
                repository = insulin,
                catalogRepository = catalogRepository,
                penPorts = PenImportPorts(registry, settings),
                clock = clock,
                idGenerator = idGenerator,
                logger = logger,
            ),
            rememberPen = RememberPenUseCase(registry, clock, logger),
            undoImport = UndoPenImportUseCase(
                DeleteRecordUseCase(
                    glucoseRepository = FakeGlucoseRepository(),
                    insulinRepository = insulin,
                    mealRepository = FakeMealRepository(),
                    clock = clock,
                    logger = logger,
                ),
            ),
            toggleAirShot = ToggleAirShotUseCase(entryService),
            penRegistry = registry,
            observeCatalog = ObserveInsulinCatalogUseCase(catalogRepository),
            resolveDefaultInsulin = ResolveDefaultInsulinUseCase(catalogRepository, insulin),
            observeDefaultSite = ObserveDefaultInjectionSiteUseCase(settings),
            observeSites = ObserveInjectionSitesUseCase(FakeSiteRepository()),
            idGenerator = idGenerator,
            logger = logger,
            clock = clock,
            formatter = InsulinDoseFormatter(Locale.US),
        ),
        scope = scope,
    )

    fun read(readId: Long, scan: PenScan) {
        controller.onReadEvent(PenReadEvent.Started(readId))
        controller.onReadEvent(PenReadEvent.Finished(readId, scan))
    }

    fun manualDose(minutesAgo: Long, units: Double, id: String = "manual-$minutesAgo"): InsulinRecord =
        InsulinRecord(
            id = id,
            insulinId = FIASP,
            category = InsulinCategory.BOLUS,
            dose = InsulinUnits(units),
            eventTime = EventTime(NOW_MS - minutesAgo * MINUTE_MS, 0),
            injectionSite = null,
            injectionSide = null,
            isAirShot = false,
            source = SourceId.MANUAL,
            externalId = null,
            updatedAtMs = NOW_MS,
        )
}

private fun hiddenBolus(): List<InsulinCatalogEntry> =
    listOf(catalogEntry("hidden-bolus", InsulinCategory.BOLUS).copy(isHidden = true))

internal fun rememberedPen(insulinId: String = FIASP) =
    RememberedPen(serial = PEN_SERIAL, model = "NovoPen 6", insulinId = insulinId, lastReadUtcMs = NOW_MS)
