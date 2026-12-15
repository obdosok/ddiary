package com.ddiary.ui.screen.composer

import com.ddiary.common.Clock
import com.ddiary.common.IdGenerator
import com.ddiary.common.LogEventCode
import com.ddiary.common.Logger
import com.ddiary.common.TraceId
import com.ddiary.diary.InjectionSiteOption
import com.ddiary.diary.InsulinEdit
import com.ddiary.diary.InsulinEntryService
import com.ddiary.diary.InsulinInput
import com.ddiary.diary.InsulinRecord
import com.ddiary.diary.InsulinRecordResult
import com.ddiary.diary.ObserveInjectionSitesUseCase
import com.ddiary.diary.ObserveInsulinCatalogUseCase
import com.ddiary.diary.RecordType
import com.ddiary.diary.ResolveDefaultInsulinUseCase
import com.ddiary.domain.DomainError
import com.ddiary.domain.SourceId
import com.ddiary.domain.insulin.InjectionSide
import com.ddiary.domain.insulin.InjectionSite
import com.ddiary.domain.insulin.InsulinCatalogEntry
import com.ddiary.domain.insulin.InsulinCategory
import com.ddiary.ui.format.InsulinDoseFormatter
import com.ddiary.ui.format.InsulinDoseParseResult
import com.ddiary.ui.screen.manualglucose.logManualGlucoseFailure
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch

/**
 * Insulin-form actions of the composer sheet: dose parsing, the catalog selection, the neutral
 * possible-duplicate confirmation, one trace reference per Save, and failure logging
 * (docs/specs/ui/0002-manual-insulin-logging.md).
 */
class InsulinFormController internal constructor(
    private val store: ComposerStateStore,
    private val environment: InsulinFormEnvironment,
) {
    private val entryService = environment.entryService
    private val idGenerator = environment.idGenerator
    private val logger = environment.logger
    private val time = environment.time
    private val formatter = environment.formatter
    private val scope = environment.scope
    private val effectChannel = environment.effectChannel
    private var catalog: List<InsulinCatalogEntry> = emptyList()
    private var siteOptions: List<InjectionSiteOption> = emptyList()
    private var pendingSave: PendingInsulinSave? = null
    private val defaultInsulin = DefaultInsulinLoader(scope, store, environment.resolveDefaultInsulin)

    init {
        scope.launch {
            environment.observeCatalog().collect { entries ->
                catalog = entries
                store.updateInsulin { it.withCatalog(entries) }
                defaultInsulin.loadIfUnselected()
            }
        }
        scope.launch {
            environment.observeSites(includeHidden = true).collect { options ->
                siteOptions = options
                store.updateInsulin { it.withSites(options) }
            }
        }
    }

    /**
     * Re-applies the loaded catalog after the state was rebuilt; an edit fills the saved record,
     * and [basalOpening] opens a prefilled Basal record whose opening values stay the discard baseline.
     */
    fun onOpened(editRecord: InsulinRecord? = null, basalOpening: InsulinFormOpening? = null) {
        pendingSave = null
        if (basalOpening != null) {
            defaultInsulin.cancel()
            store.updateInsulin {
                InsulinFormUiState(
                    doseText = basalOpening.doseText,
                    category = basalOpening.category,
                    insulinId = basalOpening.insulinId,
                    opening = basalOpening,
                ).withCatalog(catalog).withSites(siteOptions)
            }
            return
        }
        if (editRecord == null) {
            store.updateInsulin { it.withCatalog(catalog).withSites(siteOptions) }
            defaultInsulin.load(store.current().insulin.category)
            return
        }
        defaultInsulin.cancel()
        val doseText = formatter.formatDose(editRecord.dose)
        store.updateInsulin {
            InsulinFormUiState(
                doseText = doseText,
                category = editRecord.category,
                insulinId = editRecord.insulinId,
                site = editRecord.injectionSite,
                side = editRecord.injectionSide,
                isAirShot = editRecord.isAirShot,
                opening = InsulinFormOpening(
                    category = editRecord.category,
                    insulinId = editRecord.insulinId,
                    doseText = doseText,
                    site = editRecord.injectionSite,
                    side = editRecord.injectionSide,
                    isAirShot = editRecord.isAirShot,
                ),
            ).withCatalog(catalog).withSites(siteOptions)
        }
    }

    fun onDoseChanged(doseText: String) {
        store.updateInsulin { it.copy(doseText = doseText, validationError = null, saveErrorVisible = false) }
    }

    fun onCategorySelected(category: InsulinCategory) {
        if (store.current().editingRecordId != null) return
        store.updateInsulin {
            it.copy(category = category, validationError = null, saveErrorVisible = false)
                .withCatalog(catalog)
        }
        defaultInsulin.load(category)
    }

    fun onInsulinSelected(insulinId: String) {
        defaultInsulin.cancel()
        store.updateInsulin {
            if (it.insulinsOfCategory.none { entry -> entry.id == insulinId }) {
                it
            } else {
                it.copy(insulinId = insulinId, pickerVisible = false, validationError = null)
            }
        }
    }

    fun onPickerVisibilityChanged(visible: Boolean) {
        store.updateInsulin { it.copy(pickerVisible = visible) }
    }

    fun onSiteSelected(site: InjectionSite?) {
        store.updateInsulin {
            it.copy(site = site, side = if (site == null) null else it.side, saveErrorVisible = false)
                .withSites(siteOptions)
        }
    }

    fun onSideClicked(side: InjectionSide) {
        store.updateInsulin { current ->
            if (current.site == null) {
                current
            } else {
                current.copy(side = if (current.side == side) null else side, saveErrorVisible = false)
            }
        }
    }

    val onAirShotChanged: (Boolean) -> Unit = { isAirShot ->
        store.updateInsulin { it.copy(isAirShot = isAirShot, saveErrorVisible = false) }
    }

    fun onSaveClicked() {
        val composer = store.current()
        if (composer.isDeleting) return
        val snapshot = composer.insulin
        if (snapshot.isSaving || snapshot.pendingDuplicate != null) return
        when (val parsed = formatter.parse(snapshot.doseText)) {
            InsulinDoseParseResult.Empty ->
                store.setDoseError(InsulinValidationError.REQUIRED)

            InsulinDoseParseResult.NotANumber ->
                store.setDoseError(InsulinValidationError.NOT_A_NUMBER)

            InsulinDoseParseResult.NotPositive ->
                store.setDoseError(InsulinValidationError.NOT_POSITIVE)

            is InsulinDoseParseResult.Valid -> {
                val insulinId = snapshot.insulinId
                if (insulinId == null) {
                    store.setDoseError(InsulinValidationError.CHOOSE_INSULIN)
                } else {
                    val recordId = composer.editingRecordId
                    if (recordId == null) {
                        val input = InsulinInput(
                            insulinId = insulinId,
                            doseUnits = parsed.units.units,
                            eventTime = composer.time.selected,
                            source = SourceId.MANUAL,
                            injectionSite = snapshot.site,
                            injectionSide = snapshot.side,
                        )
                        val traceId = TraceId(idGenerator.nextId())
                        write(traceId, pendingInput = input) { entryService.record(input, traceId) }
                    } else if (!snapshot.differsFromOpening() && composer.time.selected == composer.time.opening) {
                        store.update { it.closed() }
                    } else {
                        val traceId = TraceId(idGenerator.nextId())
                        write(traceId, pendingInput = null) {
                            InsulinRecordResult.Saved(
                                entryService.edit(
                                    id = recordId,
                                    input = InsulinEdit(
                                        insulinId = insulinId,
                                        doseUnits = parsed.units.units,
                                        eventTime = composer.time.selected,
                                        injectionSite = snapshot.site,
                                        injectionSide = snapshot.side,
                                        isAirShot = snapshot.isAirShot,
                                    ),
                                    traceId = traceId,
                                ),
                            )
                        }
                    }
                }
            }
        }
    }

    fun onDuplicateAnswered(confirmed: Boolean) {
        val pending = pendingSave ?: return
        pendingSave = null
        store.updateInsulin { it.copy(pendingDuplicate = null) }
        if (confirmed) {
            val input = pending.input.copy(duplicateConfirmed = true)
            write(pending.traceId, pendingInput = input) { entryService.record(input, pending.traceId) }
        }
    }

    private fun write(
        traceId: TraceId,
        pendingInput: InsulinInput?,
        call: suspend () -> InsulinRecordResult,
    ) {
        store.updateInsulin { it.copy(isSaving = true, validationError = null, saveErrorVisible = false) }
        scope.launch {
            val outcome = runCatching { call() }
            store.updateInsulin { it.copy(isSaving = false) }
            val failure = outcome.exceptionOrNull()
            if (failure is CancellationException || failure is Error) throw failure
            val result = outcome.getOrNull()
            when {
                failure != null -> handleInsulinWriteFailure(failure, traceId, store, logger, time)

                result is InsulinRecordResult.Saved -> {
                    pendingSave = null
                    store.updateInsulin { it.copy(pendingDuplicate = null) }
                    environment.onSaved(RecordType.INSULIN, result.record.id, pendingInput == null)
                    store.update { it.closed() }
                    effectChannel.send(ComposerUiEffect.Saved)
                }

                result is InsulinRecordResult.PossibleDuplicate && pendingInput != null -> {
                    pendingSave = PendingInsulinSave(pendingInput, traceId)
                    store.updateInsulin { it.withDuplicatePrompt(result.existing, formatter) }
                }
            }
        }
    }

    private data class PendingInsulinSave(val input: InsulinInput, val traceId: TraceId)
}

private val INSULIN_SAVE_FAILED = LogEventCode("ui.insulin_save_failed")

private fun handleInsulinWriteFailure(
    failure: Throwable,
    traceId: TraceId,
    store: ComposerStateStore,
    logger: Logger,
    time: Clock,
) {
    when {
        failure is DomainError.NotFound -> store.update { it.closed() }

        failure is DomainError.Validation && failure.field == DomainError.Field.INSULIN_UNITS ->
            store.setDoseError(InsulinValidationError.NOT_POSITIVE)

        failure is DomainError.Validation && failure.field == DomainError.Field.INSULIN_ID ->
            store.setDoseError(InsulinValidationError.CHOOSE_INSULIN)

        failure is DomainError.Validation || failure is DomainError.Storage ->
            store.updateInsulin { it.copy(saveErrorVisible = true) }

        else -> {
            // A failure the entry service did not log: the form logs it once, redacted (ADR 0008).
            logManualGlucoseFailure(
                logger = logger,
                utcEpochMs = time.nowUtcEpochMs(),
                eventCode = INSULIN_SAVE_FAILED,
                traceId = traceId,
                failure = failure,
            )
            store.updateInsulin { it.copy(saveErrorVisible = true) }
        }
    }
}

/**
 * The default insulin of a type is a storage read, so it lands after the sheet is visible: the
 * chip shows "…" until it or the catalog arrives (docs/specs/ui/0002-manual-insulin-logging.md).
 */
private class DefaultInsulinLoader(
    private val scope: CoroutineScope,
    private val store: ComposerStateStore,
    private val resolveDefaultInsulin: ResolveDefaultInsulinUseCase,
) {
    private var job: Job? = null

    fun load(category: InsulinCategory) {
        job?.cancel()
        job = scope.launch {
            val defaultId = resolveDefaultInsulin(category)
            store.updateInsulin { it.withDefaultInsulin(category, defaultId) }
        }
    }

    /** Re-resolves the default after a catalog that was empty when the sheet opened arrives. */
    fun loadIfUnselected() {
        val state = store.current().insulin
        if (state.insulinId == null && state.insulinsOfCategory.isNotEmpty()) load(state.category)
    }

    fun cancel() {
        job?.cancel()
    }
}

private fun ComposerStateStore.updateInsulin(transform: (InsulinFormUiState) -> InsulinFormUiState) {
    update { it.copy(insulin = transform(it.insulin)) }
}

private fun ComposerStateStore.setDoseError(error: InsulinValidationError) {
    updateInsulin { it.copy(validationError = error, saveErrorVisible = false) }
}

private fun InsulinFormUiState.withCatalog(entries: List<InsulinCatalogEntry>): InsulinFormUiState {
    val ofCategory = entries.filter { entry ->
        entry.category == category && (!entry.isHidden || entry.id == insulinId)
    }
    return copy(
        insulinId = insulinId?.takeIf { id -> entries.isEmpty() || ofCategory.any { it.id == id } },
        insulinsOfCategory = ofCategory,
    )
}

private fun InsulinFormUiState.withSites(options: List<InjectionSiteOption>): InsulinFormUiState = copy(
    customSites = options.filter { option -> !option.isBuiltIn && (!option.isHidden || option.site == site) },
)

private fun InsulinFormUiState.withDefaultInsulin(
    category: InsulinCategory,
    defaultId: String?,
): InsulinFormUiState {
    val sameAsOpening = category == opening.category && insulinId == opening.insulinId
    val applies = category == this.category && (sameAsOpening || insulinId == null)
    if (!applies) return this
    return copy(
        insulinId = defaultId,
        opening = if (sameAsOpening) opening.copy(insulinId = defaultId) else opening,
        validationError = if (defaultId != null && validationError == InsulinValidationError.CHOOSE_INSULIN) {
            null
        } else {
            validationError
        },
    )
}

private fun InsulinFormUiState.withDuplicatePrompt(
    existing: InsulinRecord,
    formatter: InsulinDoseFormatter,
): InsulinFormUiState = copy(
    pendingDuplicate = InsulinDuplicatePrompt(
        category = existing.category,
        doseText = formatter.formatDose(existing.dose),
        timeText = formatter.formatTime(existing.eventTime),
        fromNfcPen = existing.source == SourceId.NFC_PEN,
    ),
)

internal data class InsulinFormEnvironment(
    val entryService: InsulinEntryService,
    val observeCatalog: ObserveInsulinCatalogUseCase,
    val observeSites: ObserveInjectionSitesUseCase,
    val resolveDefaultInsulin: ResolveDefaultInsulinUseCase,
    val idGenerator: IdGenerator,
    val logger: Logger,
    val time: Clock,
    val formatter: InsulinDoseFormatter,
    val scope: CoroutineScope,
    val effectChannel: Channel<ComposerUiEffect>,
    val onSaved: (RecordType, String, Boolean) -> Unit,
)
