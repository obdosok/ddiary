package com.ddiary.insights

import com.ddiary.common.Clock
import com.ddiary.common.LogEventCode
import com.ddiary.common.LogRecord
import com.ddiary.common.Logger
import com.ddiary.common.RedactedError
import com.ddiary.common.Severity
import com.ddiary.common.TraceId
import kotlin.coroutines.cancellation.CancellationException

private val TARGET_RANGE_WRITE_FAILED = LogEventCode("insights.target_range_write_failed")

/**
 * Writes the user's target range; a store failure is logged once redacted with no values and
 * returns [UpdateTargetRangeResult.StorageFailed]. Cancellation and fatal [Error] are control
 * flow and are rethrown unlogged (ADR 0008; docs/specs/0007-insights.md §1).
 */
class UpdateTargetRangeUseCase(
    private val store: LevelBSettingsStore,
    private val clock: Clock,
    private val logger: Logger,
) {
    suspend operator fun invoke(range: TargetRange, traceId: TraceId): UpdateTargetRangeResult {
        val result = runCatching { store.saveTargetRange(range) }
        val failure = result.exceptionOrNull()
        if (failure != null) {
            if (failure is CancellationException || failure is Error) throw failure
            logger.log(
                LogRecord(
                    traceId = traceId,
                    utcEpochMs = clock.nowUtcEpochMs(),
                    severity = Severity.ERROR,
                    eventCode = TARGET_RANGE_WRITE_FAILED,
                    error = RedactedError.from(failure),
                ),
            )
            return UpdateTargetRangeResult.StorageFailed
        }
        return UpdateTargetRangeResult.Saved
    }
}
