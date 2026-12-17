package com.ddiary.diary

import com.ddiary.common.TraceId
import com.ddiary.domain.DomainError
import com.ddiary.domain.PullBatch
import com.ddiary.domain.PullResult
import com.ddiary.domain.PullSource
import com.ddiary.domain.SourceId
import kotlin.concurrent.Volatile
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Single entry point every sync trigger calls: pulls a source page by page, routes each page's
 * events then saves the next cursor (idempotent replay on failure), joins concurrent calls instead
 * of starting another, and records the attempt for the status line (docs/specs/0004-diary.md).
 */
class SyncSourceUseCase<C>(
    private val source: SourceId,
    private val pullSource: PullSource<C>,
    private val codec: SyncCursorCodec<C>,
    private val router: IngestionRouter,
    private val store: SyncCursorStore,
    private val scope: CoroutineScope,
) {
    private val mutex = Mutex()

    @Volatile
    private var inFlight: Deferred<SyncResult>? = null

    suspend operator fun invoke(traceId: TraceId): SyncResult {
        val job = mutex.withLock {
            inFlight?.takeIf { !it.isCompleted } ?: scope.async(start = CoroutineStart.LAZY) {
                runSync(traceId)
            }.also { created ->
                inFlight = created
                created.invokeOnCompletion {
                    if (inFlight === created) inFlight = null
                }
            }
        }
        job.start()
        return job.await()
    }

    private suspend fun runSync(traceId: TraceId): SyncResult {
        var state: SyncState<C>? = null
        return try {
            val row = store.find(source, traceId)
            val current = SyncState(
                row = row,
                cursor = row?.takeIf { it.cursorValue.isNotEmpty() }
                    ?.let { codec.decode(it.cursorValue, it.pinnedSourceId) },
            )
            state = current
            syncPages(current, traceId)
        } catch (error: DomainError) {
            handleDomainFailure(state, error, traceId)
        }
    }

    private suspend fun handleDomainFailure(
        state: SyncState<C>?,
        error: DomainError,
        traceId: TraceId,
    ): SyncResult {
        val result = when (error) {
            is DomainError.Network, is DomainError.Unavailable -> SyncResult.Unreachable
            else -> SyncResult.Failed
        }
        val statusResult = runCatching { recordStatus(state?.row, resultCodeFor(result), traceId) }
        val statusFailure = statusResult.exceptionOrNull()
        if (statusFailure != null) {
            if (statusFailure !is DomainError.Storage) throw statusFailure
            // The failed status write was already logged by persistSyncStorage; report Failed anyway.
            return SyncResult.Failed
        }
        return result
    }

    private suspend fun syncPages(state: SyncState<C>, traceId: TraceId): SyncResult {
        while (true) {
            when (val pulled = pullSource.fetchSince(state.cursor)) {
                PullResult.NewSourceInstallation -> {
                    recordStatus(state.row, CODE_NEW_INSTALLATION, traceId)
                    return SyncResult.NewSourceInstallation
                }
                is PullResult.Page -> {
                    val completed = applyPage(state, pulled.batch, traceId)
                    if (completed != null) return completed
                }
            }
        }
    }

    private suspend fun applyPage(
        state: SyncState<C>,
        batch: PullBatch<C>,
        traceId: TraceId,
    ): SyncResult? {
        val routed = router.route(batch.events, traceId)
        state.pages++
        state.written += routed.written
        state.ignored += routed.ignored
        state.skipped += batch.skipped + routed.skipped
        state.unmatchedProduct += routed.unmatchedProduct
        val nextRow = pageRow(state.row, batch.nextCursor)
        // Replay after a failed cursor save is safe: imports deduplicate by (source, external_id)
        // and ignore an equal revision (docs/specs/0003-core-data.md).
        store.save(nextRow, traceId)
        state.row = nextRow
        return if (batch.hasMore) {
            val next = batch.nextCursor
            if (next == null) {
                recordStatus(state.row, CODE_FAILED, traceId)
                SyncResult.Failed
            } else {
                state.cursor = next
                null
            }
        } else {
            recordStatus(state.row, CODE_SYNCED, traceId)
            SyncResult.Synced(
                pages = state.pages,
                written = state.written,
                ignored = state.ignored,
                skipped = state.skipped,
                unmatchedProduct = state.unmatchedProduct,
            )
        }
    }

    private fun pageRow(row: SyncCursor?, nextCursor: C?): SyncCursor {
        val now = store.nowUtcEpochMs()
        val current = row ?: emptyRow(now)
        if (nextCursor == null) return current.copy(updatedAtMs = now)
        val stored = codec.encode(nextCursor)
        return current.copy(
            cursorValue = stored.cursorValue,
            pinnedSourceId = stored.pinnedSourceId,
            updatedAtMs = now,
        )
    }

    private suspend fun recordStatus(row: SyncCursor?, resultCode: String, traceId: TraceId) {
        val now = store.nowUtcEpochMs()
        val current = row ?: emptyRow(now)
        val updated = current.copy(
            lastAttemptAtMs = now,
            lastSuccessAtMs = if (resultCode == CODE_SYNCED) now else current.lastSuccessAtMs,
            resultCode = resultCode,
            updatedAtMs = now,
        )
        store.save(updated, traceId)
    }

    private fun emptyRow(now: Long): SyncCursor = SyncCursor(
        source = source,
        cursorValue = "",
        pinnedSourceId = null,
        lastAttemptAtMs = null,
        lastSuccessAtMs = null,
        resultCode = null,
        updatedAtMs = now,
    )

    private fun resultCodeFor(result: SyncResult): String = when (result) {
        is SyncResult.Synced -> CODE_SYNCED
        SyncResult.NewSourceInstallation -> CODE_NEW_INSTALLATION
        SyncResult.Unreachable -> CODE_UNREACHABLE
        SyncResult.Failed -> CODE_FAILED
    }

    private class SyncState<C>(
        var row: SyncCursor?,
        var cursor: C?,
    ) {
        var pages = 0
        var written = 0
        var ignored = 0
        var skipped = 0
        var unmatchedProduct = 0
    }

    private companion object {
        const val CODE_SYNCED = "synced"
        const val CODE_NEW_INSTALLATION = "new_installation"
        const val CODE_UNREACHABLE = "unreachable"
        const val CODE_FAILED = "failed"
    }
}
