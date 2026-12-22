package com.ddiary.diary

import com.ddiary.common.Clock
import com.ddiary.common.LogEventCode
import com.ddiary.common.LogRecord
import com.ddiary.common.Logger
import com.ddiary.common.RedactedError
import com.ddiary.common.Severity
import com.ddiary.common.TraceId
import kotlin.coroutines.cancellation.CancellationException

/**
 * The newest stored pen counter of every remembered pen, asked before a pen read (docs/specs/0004-diary.md
 * section 2). A storage failure gives no counter, so the whole memory is read, and is logged once.
 */
class KnownPenCountersUseCase(
    private val penRegistry: PenRegistry,
    private val clock: Clock,
    private val logger: Logger,
) {
    suspend operator fun invoke(traceId: TraceId): Map<String, Long> =
        runCatching { penRegistry.newestStoredCounters() }.getOrElse { failure ->
            if (failure is CancellationException || failure is Error) throw failure
            logger.log(
                LogRecord(
                    traceId = traceId,
                    utcEpochMs = clock.nowUtcEpochMs(),
                    severity = Severity.WARN,
                    eventCode = LogEventCode("diary.pen_counters_read_failed"),
                    error = RedactedError.from(failure),
                ),
            )
            emptyMap()
        }
}
