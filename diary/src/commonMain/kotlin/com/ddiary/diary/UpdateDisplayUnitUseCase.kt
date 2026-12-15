package com.ddiary.diary

import com.ddiary.common.Clock
import com.ddiary.common.LogEventCode
import com.ddiary.common.LogRecord
import com.ddiary.common.Logger
import com.ddiary.common.RedactedError
import com.ddiary.common.Severity
import com.ddiary.common.TraceId
import com.ddiary.domain.DomainError
import com.ddiary.domain.glucose.DisplayUnit
import kotlin.coroutines.cancellation.CancellationException

/**
 * Write path for the display-unit setting: a failed write is logged once with the caller's
 * `TraceId` and no values, and surfaces as [DomainError.Storage] (ADR 0008; UI spec 0005).
 */
class UpdateDisplayUnitUseCase(
    private val repository: SettingsRepository,
    private val clock: Clock,
    private val logger: Logger,
) {
    suspend operator fun invoke(unit: DisplayUnit, traceId: TraceId) {
        val failure = runCatching { repository.setDisplayUnit(unit) }.exceptionOrNull()
        if (failure != null) {
            if (!isLoggableFailure(failure)) throw failure
            throw storageFailure(failure, traceId)
        }
    }

    private fun storageFailure(failure: Throwable, traceId: TraceId): DomainError.Storage {
        logger.log(
            LogRecord(
                traceId = traceId,
                utcEpochMs = clock.nowUtcEpochMs(),
                severity = Severity.ERROR,
                eventCode = SETTING_WRITE_FAILED,
                error = RedactedError.from(failure),
            ),
        )
        return DomainError.Storage(failure)
    }

    /**
     * Cancellation and fatal [Error] are control flow, not failures, so they are never logged as one
     * (ADR 0008 Decision 7 amendment).
     */
    private fun isLoggableFailure(cause: Throwable): Boolean = cause !is CancellationException && cause !is Error

    private companion object {
        val SETTING_WRITE_FAILED = LogEventCode("diary.setting_write_failed")
    }
}
