package com.ddiary.calibration

import com.ddiary.common.Clock
import com.ddiary.common.IdGenerator
import com.ddiary.common.LogEventCode
import com.ddiary.common.LogRecord
import com.ddiary.common.Logger
import com.ddiary.common.RedactedError
import com.ddiary.common.Severity
import com.ddiary.common.TraceId
import com.ddiary.dataf.CheckVerdict
import com.ddiary.dataf.LevelFStorageException
import com.ddiary.dataf.SensorSession
import com.ddiary.diary.GlucoseEntryService
import com.ddiary.diary.GlucoseReading
import com.ddiary.domain.DomainError
import com.ddiary.domain.EventTime
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Keeps the meter correction of the open `ddiary` sensor session up to date (docs/specs/0010-calibration.md
 * items 1-2 and 9-12). [reconcile] makes one pass: it pairs the session's active manual fingersticks with
 * `calibration_check` rows, evaluates each check once it is final (15 minutes after it) with
 * [MeterOffsetLens], builds the lens from the used, non-excluded checks (none while the setting is off),
 * and re-imports the slots whose shown value changed (the whole session on a process's first pass for it).
 * [run] triggers passes from the observed data.
 *
 * Failures never reach the pipeline or the caller: each is logged once per pass, without values, and the
 * next pass retries the work; cancellation propagates. A pass that fails before its re-import keeps the
 * earlier snapshot, so the re-import is recomputed next time.
 */
class CalibrationCoordinator(
    private val ports: CalibrationPorts,
    entries: GlucoseEntryService,
    private val clock: Clock,
    private val idGenerator: IdGenerator,
    private val logger: Logger,
) {
    private val revisions = RevisionSource(clock)
    private val guarded = GuardedLens(IdentityCalibrationLens, clock, idGenerator, logger)
    private val reimporter = SlotReimporter(ports.store, entries, revisions)
    private val evaluator = CheckEvaluator(ports.store, ports.checks)
    private val mutex = Mutex()
    private var applied: Applied? = null

    /**
     * Give this to [DirectCgmPipeline]. Its lens is bound to the session of the last pass and shows the
     * factory value for any other sensor, never throws, and shows the factory value if it fails; its
     * revisions order the pipeline's writes with the coordinator's re-imports.
     */
    val calibration = SlotCalibration(guarded, revisions)

    /**
     * One pass. Returns the time (epoch ms) at which a check becomes final, so the caller can pass again
     * then, or `null` when no check is waiting or the pass failed.
     */
    suspend fun reconcile(): Long? = mutex.withLock {
        val traceId = TraceId(idGenerator.nextId())
        try {
            pass(traceId)
        } catch (failure: LevelFStorageException) {
            logFailure(traceId, CHECK_STORE_FAILED, failure)
            null
        }
    }

    /** Passes on each change of the session, fingersticks, checks and setting, and when a check turns final. */
    suspend fun run() {
        val traceId = TraceId(idGenerator.nextId())
        try {
            combine(ports.store.sessions.observeCurrent(), ports.setting.observeEnabled()) { session, _ -> session }
                .collectLatest { session ->
                    if (session == null) {
                        settle()
                    } else {
                        combine(
                            ports.fingersticks.observeManualReadingsFrom(session.startedAt.utcEpochMs),
                            ports.checks.observeSession(session.id),
                        ) { _, _ -> }.collectLatest { settle() }
                    }
                }
        } catch (failure: LevelFStorageException) {
            logFailure(traceId, CHECK_STORE_FAILED, failure)
        } catch (failure: DomainError.Storage) {
            logFailure(traceId, DIARY_READ_FAILED, failure)
        }
    }

    private suspend fun settle() {
        var due = reconcile()
        while (due != null) {
            delay((due - clock.nowUtcEpochMs()).coerceAtLeast(MIN_WAIT_MS))
            due = reconcile()
        }
    }

    private suspend fun pass(traceId: TraceId): Long? {
        val session = ports.store.sessions.observeCurrent().first()
        return if (session == null) {
            applied = null
            guarded.set(null, IdentityCalibrationLens)
            null
        } else {
            passFor(session, traceId)
        }
    }

    private suspend fun passFor(session: SensorSession, traceId: TraceId): Long? {
        val enabled = ports.setting.observeEnabled().first()
        val now = EventTime(clock.nowUtcEpochMs(), clock.currentUtcOffsetSeconds())
        val sticks = readFingersticks(session, now, traceId) ?: return null
        val stored = ports.checks.observeSession(session.id).first()
        val rows = evaluator.sync(session, sticks, stored, now)
        val newUsed = CheckEvaluator.usedChecks(rows, enabled)
        guarded.set(session.serial, usedChecksLens(newUsed))
        // The first pass for a session in this process cannot know what Level A shows (a fingerstick or the
        // setting may have changed while nothing ran), so it re-imports the whole session once; the setting
        // is not persisted by this task, so there is nothing cheaper that is also correct.
        val baseline = applied?.takeIf { it.sessionId == session.id }
        val done = when {
            baseline == null -> reimporting(traceId) {
                reimporter.reimportSession(session.serial, session.startedAt.utcEpochMs, newUsed, traceId)
            }
            newUsed != baseline.used -> reimporting(traceId) {
                reimporter.reimport(session.serial, baseline.used, newUsed, traceId)
            }
            else -> true
        }
        if (done) applied = Applied(session.id, newUsed)
        return rows.filter { it.verdict == CheckVerdict.PENDING }
            .minOfOrNull { it.checkedAtMs + CheckEvaluator.DECISION_DELAY_MS }
    }

    private suspend fun readFingersticks(
        session: SensorSession,
        now: EventTime,
        traceId: TraceId,
    ): List<GlucoseReading>? {
        val read = runReadingCatching(traceId) {
            ports.fingersticks.observeManualReadingsFrom(session.startedAt.utcEpochMs).first()
        }
        return read?.filter { it.eventTime.utcEpochMs <= now.utcEpochMs }
    }

    private suspend fun <T> runReadingCatching(traceId: TraceId, read: suspend () -> T): T? =
        try {
            read()
        } catch (failure: DomainError.Storage) {
            logFailure(traceId, DIARY_READ_FAILED, failure)
            null
        }

    /** True when the slots are up to date; failures are logged once here or by `GlucoseEntryService`. */
    private suspend fun reimporting(traceId: TraceId, work: suspend () -> Unit): Boolean =
        try {
            work()
            true
        } catch (failure: LevelFStorageException) {
            logFailure(traceId, REIMPORT_FAILED, failure)
            false
        } catch (_: DomainError.Storage) {
            // GlucoseEntryService has already logged this failure with the same trace id.
            false
        }

    private fun logFailure(traceId: TraceId, code: LogEventCode, failure: Throwable) {
        logger.log(
            LogRecord(
                traceId = traceId,
                utcEpochMs = clock.nowUtcEpochMs(),
                severity = Severity.ERROR,
                eventCode = code,
                error = RedactedError.from(failure),
            ),
        )
    }

    private class Applied(val sessionId: String, val used: List<UsedCheck>)

    private companion object {
        const val MIN_WAIT_MS = 1L
        val CHECK_STORE_FAILED = LogEventCode("calibration.check_store_failed")
        val REIMPORT_FAILED = LogEventCode("calibration.reimport_failed")
        val DIARY_READ_FAILED = LogEventCode("calibration.diary_read_failed")
    }
}
