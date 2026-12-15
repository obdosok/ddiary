package com.ddiary.ui.screen.composer

import com.ddiary.common.Clock
import com.ddiary.common.IdGenerator
import com.ddiary.common.LogEventCode
import com.ddiary.common.LogRecord
import com.ddiary.common.Logger
import com.ddiary.common.RedactedError
import com.ddiary.common.Severity
import com.ddiary.common.TraceId
import com.ddiary.diary.InsulinEntryService
import com.ddiary.diary.InsulinInput
import com.ddiary.diary.InsulinRecord
import com.ddiary.diary.InsulinRecordResult
import com.ddiary.diary.ObserveInsulinCatalogUseCase
import com.ddiary.diary.ResolveDefaultInsulinUseCase
import com.ddiary.domain.DomainError
import com.ddiary.domain.SourceId
import com.ddiary.domain.insulin.InjectionSide
import com.ddiary.domain.insulin.InjectionSite
import com.ddiary.domain.insulin.InsulinCatalogEntry
import com.ddiary.domain.insulin.InsulinCategory
import com.ddiary.ui.format.InsulinDoseFormatter
import com.ddiary.ui.format.InsulinDoseParseResult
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
    }

    /** Clears a pending confirmation and re-applies the loaded catalog after the state was rebuilt. */
    fun onOpened() {
        pendingSave = null
        store.updateInsulin { it.withCatalog(catalog) }
        defaultInsulin.load(store.current().insulin.category)
    }

    fun onDoseChanged(doseText: String) {
        store.updateInsulin { it.copy(doseText = doseText, validationError = null, saveErrorVisible = false) }
    }

    fun onCategorySelected(category: InsulinCategory) {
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

    fun onSaveClicked() {
        val snapshot = store.current().insulin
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
                    save(
                        input = InsulinInput(
                            insulinId = insulinId,
                            doseUnits = parsed.units.units,
                            eventTime = store.current().time.selected,
                            source = SourceId.MANUAL,
                            injectionSite = snapshot.site,
                            injectionSide = snapshot.side,
                        ),
                        traceId = TraceId(idGenerator.nextId()),
                    )
                }
            }
        }
    }

    fun onDuplicateAnswered(confirmed: Boolean) {
        val pending = pendingSave ?: return
        pendingSave = null
        store.updateInsulin { it.copy(pendingDuplicate = null) }
        if (confirmed) save(pending.input.copy(duplicateConfirmed = true), pending.traceId)
    }

    private fun save(input: InsulinInput, traceId: TraceId) {
        store.updateInsulin { it.copy(isSaving = true, validationError = null, saveErrorVisible = false) }
        scope.launch {
            val outcome = runCatching { entryService.record(input, traceId) }
            store.updateInsulin { it.copy(isSaving = false) }
            val failure = outcome.exceptionOrNull()
            if (failure is CancellationException || failure is Error) throw failure
            val result = outcome.getOrNull()
            when {
                failure is DomainError.Validation && failure.field == DomainError.Field.INSULIN_UNITS ->
                    store.setDoseError(InsulinValidationError.NOT_POSITIVE)

                failure is DomainError.Validation && failure.field == DomainError.Field.INSULIN_ID ->
                    store.setDoseError(InsulinValidationError.CHOOSE_INSULIN)

                failure is DomainError.Validation || failure is DomainError.Storage ->
                    store.updateInsulin { it.copy(saveErrorVisible = true) }

                failure != null -> {
                    // A failure the entry service did not log: the form logs it once, redacted (ADR 0008).
                    logger.log(
                        LogRecord(
                            traceId = traceId,
                            utcEpochMs = time.nowUtcEpochMs(),
                            severity = Severity.ERROR,
                            eventCode = SAVE_FAILED,
                            error = RedactedError.from(failure),
                        ),
                    )
                    store.updateInsulin { it.copy(saveErrorVisible = true) }
                }

                result is InsulinRecordResult.Saved -> {
                    pendingSave = null
                    store.updateInsulin { it.copy(pendingDuplicate = null) }
                    store.update { it.copy(isOpen = false, discardDialogVisible = false) }
                    effectChannel.send(ComposerUiEffect.Saved)
                }

                result is InsulinRecordResult.PossibleDuplicate -> {
                    pendingSave = PendingInsulinSave(input, traceId)
                    store.updateInsulin { it.withDuplicatePrompt(result.existing, formatter) }
                }
            }
        }
    }

    private data class PendingInsulinSave(val input: InsulinInput, val traceId: TraceId)

    private companion object {
        val SAVE_FAILED = LogEventCode("ui.insulin_save_failed")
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
    val ofCategory = entries.filter { it.category == category }
    return copy(
        insulinId = insulinId?.takeIf { id -> ofCategory.any { it.id == id } },
        insulinsOfCategory = ofCategory,
    )
}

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
    val resolveDefaultInsulin: ResolveDefaultInsulinUseCase,
    val idGenerator: IdGenerator,
    val logger: Logger,
    val time: Clock,
    val formatter: InsulinDoseFormatter,
    val scope: CoroutineScope,
    val effectChannel: Channel<ComposerUiEffect>,
)
