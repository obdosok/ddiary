package com.ddiary.ui.screen.pen

import com.ddiary.common.TraceId
import com.ddiary.diary.InsulinRecord
import com.ddiary.diary.PenImportResult
import com.ddiary.diary.PenImportWindow
import com.ddiary.domain.insulin.PenScan
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * State holder of the pen sheet: the app shell reports reads through [onReadEvent]; a finished read is imported
 * at once for a remembered pen, and a new pen waits for its insulin and import window. Nothing is written until Save
 * or a remembered pen's read (docs/specs/ui/0009-nfc-pen-scan-flow.md sections 2 and 3).
 */
class PenSheetController(
    private val dependencies: PenSheetDependencies,
    private val scope: CoroutineScope,
) {
    private val presenter = PenSheetPresenter(dependencies)
    private val mutableState = MutableStateFlow<PenSheetUiState>(PenSheetUiState.Hidden)
    val state: StateFlow<PenSheetUiState> = mutableState.asStateFlow()
    private val mutableReadId = MutableStateFlow<Long?>(null)

    /** The read the sheet or card shows now; each read gets its own card window and closing time. */
    val readId: StateFlow<Long?> = mutableReadId.asStateFlow()
    private var activeReadId: Long?
        get() = mutableReadId.value
        set(value) {
            mutableReadId.value = value
        }
    private var pendingRead: PendingRead? = null
    private var savedRecords: Map<String, InsulinRecord> = emptyMap()

    fun onReadEvent(event: PenReadEvent) {
        when (event) {
            is PenReadEvent.Started -> {
                // A second tap replaces whatever is open; an import already running finishes, its result is dropped.
                activeReadId = event.readId
                pendingRead = null
                savedRecords = emptyMap()
                mutableState.value = PenSheetUiState.Reading
            }

            is PenReadEvent.Finished -> if (activeReadId == event.readId) {
                scope.launch { importScan(PendingRead(event.readId, event.scan), window = null, saveTrace = null) }
            }

            is PenReadEvent.Failed -> if (activeReadId == event.readId) {
                mutableState.value = PenSheetUiState.Error(event.reason.toError())
            }
        }
    }

    fun onInsulinSelected(insulinId: String) {
        val current = mutableState.value
        if (current is PenSheetUiState.NewPen && !current.isSaving) {
            mutableState.value = current.copy(selectedInsulinId = insulinId)
        }
    }

    fun onWindowSelected(window: PenImportWindow) {
        val current = mutableState.value
        if (current is PenSheetUiState.NewPen && !current.isSaving) mutableState.value = current.copy(window = window)
    }

    /** Remembers the pen, then imports the chosen window; a second tap while saving is ignored. */
    fun onSave() {
        val pending = pendingRead
        val current = (mutableState.value as? PenSheetUiState.NewPen)?.takeIf { it.canSave }
        val insulinId = current?.selectedInsulinId
        if (pending == null || current == null || insulinId == null) return
        if (!mutableState.compareAndSet(current, current.copy(isSaving = true))) return
        scope.launch {
            val traceId = TraceId(dependencies.idGenerator.nextId())
            val scan = pending.scan
            attempt { dependencies.rememberPen(scan.serial, scan.model, insulinId, traceId) }
                .onSuccess { importScan(pending, current.window, traceId) }
                .onFailure {
                    presenter.logFailure(it, traceId)
                    if (activeReadId == pending.readId) {
                        mutableState.value = PenSheetUiState.Error(PenSheetError.GENERIC)
                    }
                }
        }
    }

    fun onAirShotToggled(recordId: String) {
        val current = (mutableState.value as? PenSheetUiState.Result)?.takeIf { !it.isBusy }
        val record = savedRecords[recordId]
        val readId = activeReadId
        if (current == null || record == null || readId == null) return
        mutableState.value = current.copy(isBusy = true, actionFailed = false)
        scope.launch {
            val traceId = TraceId(dependencies.idGenerator.nextId())
            attempt { dependencies.toggleAirShot.toggle(record, traceId) }
                .onSuccess { updated ->
                    savedRecords = savedRecords + (updated.id to updated)
                    updateResult(readId) { result ->
                        result.copy(
                            doses = result.doses.map {
                                if (it.recordId == updated.id) it.copy(isAirShot = updated.isAirShot) else it
                            },
                            isBusy = false,
                        )
                    }
                }
                .onFailure {
                    presenter.logFailure(it, traceId)
                    updateResult(readId) { result -> result.copy(isBusy = false, actionFailed = true) }
                }
        }
    }

    /** Deletes exactly the doses this read wrote, like History's delete, then closes the sheet. */
    fun onUndoImport() {
        val current = (mutableState.value as? PenSheetUiState.Result)?.takeIf { !it.isBusy && it.doses.isNotEmpty() }
        val readId = activeReadId
        if (current == null || readId == null) return
        mutableState.value = current.copy(isBusy = true, actionFailed = false)
        scope.launch {
            val traceId = TraceId(dependencies.idGenerator.nextId())
            attempt { dependencies.undoImport(current.doses.map { it.recordId }, traceId) }
                .onSuccess { if (activeReadId == readId) close() }
                .onFailure {
                    presenter.logFailure(it, traceId)
                    updateResult(readId) { result -> result.copy(isBusy = false, actionFailed = true) }
                }
        }
    }

    /** Cancel, the scrim, back, a swipe and the card's own time; nothing closes it while it reads or writes. */
    fun onDismiss() {
        val blocked = when (val current = mutableState.value) {
            PenSheetUiState.Reading -> true
            is PenSheetUiState.NewPen -> current.isSaving
            is PenSheetUiState.Result -> current.isBusy
            else -> false
        }
        if (!blocked) close()
    }

    private fun close() {
        activeReadId = null
        pendingRead = null
        savedRecords = emptyMap()
        mutableState.value = PenSheetUiState.Hidden
    }

    private suspend fun importScan(read: PendingRead, window: PenImportWindow?, saveTrace: TraceId?) {
        val traceId = saveTrace ?: TraceId(dependencies.idGenerator.nextId())
        attempt {
            val result = dependencies.importer.importPenScan(read.scan, window, traceId)
            val next = when (result) {
                is PenImportResult.NewPen -> presenter.newPen(read.scan)
                is PenImportResult.Imported -> presenter.result(read.scan, result)
            }
            result to next
        }.onSuccess { (result, next) ->
            if (activeReadId == read.readId) {
                pendingRead = if (result is PenImportResult.NewPen) read else null
                savedRecords = (result as? PenImportResult.Imported)?.newRecords.orEmpty().associateBy { it.id }
                mutableState.value = next
            }
        }.onFailure {
            presenter.logFailure(it, traceId)
            if (activeReadId == read.readId) mutableState.value = PenSheetUiState.Error(PenSheetError.GENERIC)
        }
    }

    private fun updateResult(readId: Long, change: (PenSheetUiState.Result) -> PenSheetUiState.Result) {
        val current = mutableState.value
        if (activeReadId == readId && current is PenSheetUiState.Result) mutableState.value = change(current)
    }

    private data class PendingRead(val readId: Long, val scan: PenScan)
}

/** Cancellation and fatal errors propagate; every other failure comes back as a result to show and log. */
private suspend fun <T> attempt(block: suspend () -> T): Result<T> {
    val outcome = runCatching { block() }
    val failure = outcome.exceptionOrNull()
    if (failure is CancellationException || failure is Error) throw failure
    return outcome
}

private fun PenReadFailure.toError(): PenSheetError = when (this) {
    PenReadFailure.TAG_LOST -> PenSheetError.TAG_LOST
    PenReadFailure.NOT_A_PEN -> PenSheetError.NOT_A_PEN
    PenReadFailure.UNSUPPORTED -> PenSheetError.UNSUPPORTED
    PenReadFailure.MALFORMED -> PenSheetError.GENERIC
}
