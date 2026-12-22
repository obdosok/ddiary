package com.ddiary.app.store

import android.content.Context
import android.content.Intent
import android.nfc.NfcAdapter
import android.nfc.Tag
import android.provider.Settings
import com.ddiary.common.AppLocale
import com.ddiary.common.LocalOffsetResolver
import com.ddiary.common.LogEventCode
import com.ddiary.common.LogRecord
import com.ddiary.common.Severity
import com.ddiary.common.TraceId
import com.ddiary.data.SqlDelightPenRegistry
import com.ddiary.data.db.LevelADatabase
import com.ddiary.diary.ChangePenInsulinUseCase
import com.ddiary.diary.ForgetPenUseCase
import com.ddiary.diary.InsulinCatalogRepository
import com.ddiary.diary.KnownPenCountersUseCase
import com.ddiary.diary.ObserveAirShotWindowUseCase
import com.ddiary.diary.ObservePensUseCase
import com.ddiary.diary.PenImportPorts
import com.ddiary.diary.PenScanImporter
import com.ddiary.diary.RememberPenUseCase
import com.ddiary.diary.SetAirShotWindowUseCase
import com.ddiary.diary.SettingsRepository
import com.ddiary.diary.ToggleAirShotUseCase
import com.ddiary.diary.UndoPenImportUseCase
import com.ddiary.platform.logging.LoggingComponents
import com.ddiary.platform.nfcpen.PenReadResult
import com.ddiary.platform.nfcpen.PenTagReader
import com.ddiary.ui.format.InsulinDoseFormatter
import com.ddiary.ui.locale.resolveLocale
import com.ddiary.ui.screen.composer.ComposerDependencies
import com.ddiary.ui.screen.pen.PenReadEvent
import com.ddiary.ui.screen.pen.PenReadFailure
import com.ddiary.ui.screen.pen.PenSheetController
import com.ddiary.ui.screen.pen.PenSheetDependencies
import com.ddiary.ui.screen.settings.NfcPensActions
import com.ddiary.ui.screen.settings.NfcPensDependencies
import com.ddiary.ui.screen.settings.NfcPensViewModel
import com.ddiary.ui.screen.settings.NfcState
import com.ddiary.ui.screen.settings.NfcSystem
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.coroutines.cancellation.CancellationException

/** The NFC pen feature as the shell sees it: the sheet state, the Settings section's services and the tag router. */
internal class PenWiring(
    val sheet: PenSheetController,
    val nfcPens: NfcPensDependencies,
    val router: NfcTagRouter<Tag>,
)

/** Builds the pen scan flow over the process database (ADR 0010; UI spec 0009); `:app-store` only wires it. */
internal fun penWiring(
    app: DdiaryApplication,
    database: LevelADatabase,
    settingsRepository: SettingsRepository,
    catalogRepository: InsulinCatalogRepository,
    offsets: LocalOffsetResolver,
): PenWiring {
    val composer = app.composer
    val settings = app.settings
    val logging = app.logging
    val registry = SqlDelightPenRegistry(database, logging.clock, Dispatchers.IO)
    val importer = PenScanImporter(
        repository = composer.insulinRepository,
        catalogRepository = catalogRepository,
        penPorts = PenImportPorts(registry, settingsRepository),
        clock = logging.clock,
        idGenerator = logging.idGenerator,
        logger = logging.logger,
    )
    val locale = resolveLocale(AppLocale.SystemDefault, app.resources.configuration.locales[0])
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    val sheet = PenSheetController(
        dependencies = PenSheetDependencies(
            importer = importer,
            rememberPen = RememberPenUseCase(registry, logging.clock, logging.logger),
            undoImport = UndoPenImportUseCase(composer.deleteRecord),
            toggleAirShot = ToggleAirShotUseCase(composer.insulinEntryService),
            penRegistry = registry,
            observeCatalog = settings.observeInsulinCatalog,
            resolveDefaultInsulin = composer.resolveDefaultInsulin,
            observeDefaultSite = settings.observeDefaultInjectionSite,
            observeSites = settings.observeInjectionSites,
            idGenerator = logging.idGenerator,
            logger = logging.logger,
            clock = logging.clock,
            formatter = InsulinDoseFormatter(locale),
        ),
        scope = scope,
    )
    val penReader = PenTagReader(logging.clock, offsets, logging.logger, logging.idGenerator)
    val knownCounters = KnownPenCountersUseCase(registry, logging.clock, logging.logger)
    val reads = PenReads(sheet, scope, logging, knownCounters)
    return PenWiring(
        sheet = sheet,
        nfcPens = NfcPensDependencies(
            observePens = ObservePensUseCase(registry),
            observeInsulinCatalog = settings.observeInsulinCatalog,
            changePenInsulin = ChangePenInsulinUseCase(registry, catalogRepository, logging.clock, logging.logger),
            forgetPen = ForgetPenUseCase(registry, logging.clock, logging.logger),
            observeAirShotWindow = ObserveAirShotWindowUseCase(settingsRepository),
            setAirShotWindow = SetAirShotWindowUseCase(settingsRepository, logging.clock, logging.logger),
            nfcSystem = AndroidNfcSystem(app),
            clock = logging.clock,
            idGenerator = logging.idGenerator,
        ),
        router = NfcTagRouter(
            readers = listOf(NfcTagReader(penReader::canRead) { tag -> reads.start(tag, penReader::read) }),
            clock = logging.clock,
        ),
    )
}

/** Runs one pen read off the main thread and reports its life cycle to the sheet on the main thread. */
private class PenReads(
    private val sheet: PenSheetController,
    private val scope: CoroutineScope,
    private val logging: LoggingComponents,
    private val knownCounters: KnownPenCountersUseCase,
) {
    private val lastReadId = AtomicLong()

    fun start(tag: Tag, read: (Tag, Map<String, Long>) -> PenReadResult) {
        val readId = lastReadId.incrementAndGet()
        scope.launch {
            sheet.onReadEvent(PenReadEvent.Started(readId))
            val outcome = runCatching {
                withContext(Dispatchers.IO) { read(tag, knownCounters(TraceId(logging.idGenerator.nextId()))) }
            }
            val failure = outcome.exceptionOrNull()
            if (failure is CancellationException || failure is Error) throw failure
            sheet.onReadEvent(outcome.map { it.toEvent(readId) }.getOrElse { logFailure(readId) })
        }
    }

    private fun logFailure(readId: Long): PenReadEvent {
        logging.logger.log(
            LogRecord(
                traceId = TraceId(logging.idGenerator.nextId()),
                utcEpochMs = logging.clock.nowUtcEpochMs(),
                severity = Severity.ERROR,
                eventCode = LogEventCode("nfcpen.read_failed"),
                error = null,
            ),
        )
        return PenReadEvent.Failed(readId, PenReadFailure.MALFORMED)
    }
}

internal fun PenReadResult.toEvent(readId: Long): PenReadEvent = when (this) {
    is PenReadResult.Read -> PenReadEvent.Finished(readId, scan)
    PenReadResult.TagLost -> PenReadEvent.Failed(readId, PenReadFailure.TAG_LOST)
    PenReadResult.NotAPen -> PenReadEvent.Failed(readId, PenReadFailure.NOT_A_PEN)
    PenReadResult.Unsupported -> PenReadEvent.Failed(readId, PenReadFailure.UNSUPPORTED)
    PenReadResult.Malformed -> PenReadEvent.Failed(readId, PenReadFailure.MALFORMED)
}

/** Binds the Settings section's callbacks to its state holder; the NFC settings shortcut goes to the system port. */
internal fun nfcPensActions(viewModel: NfcPensViewModel, nfcSystem: NfcSystem) = NfcPensActions(
    onPenClick = viewModel::onPenClick,
    onDialogDismiss = viewModel::onDialogDismiss,
    onChangeInsulinClick = viewModel::onChangeInsulinClick,
    onInsulinChosen = viewModel::onInsulinChosen,
    onInsulinSave = viewModel::onInsulinSave,
    onForgetClick = viewModel::onForgetClick,
    onForgetConfirm = viewModel::onForgetConfirm,
    onOpenNfcSettings = nfcSystem::openNfcSettings,
    onAirShotWindowSelected = viewModel::onAirShotWindowSelected,
)

private class AndroidNfcSystem(private val context: Context) : NfcSystem {
    override fun read(): NfcState {
        val adapter = NfcAdapter.getDefaultAdapter(context) ?: return NfcState.MISSING
        return if (adapter.isEnabled) NfcState.ON else NfcState.OFF
    }

    override fun openNfcSettings() {
        context.startActivity(Intent(Settings.ACTION_NFC_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}
