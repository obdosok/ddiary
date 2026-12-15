package com.ddiary.diary

import com.ddiary.common.Clock
import com.ddiary.common.LogEventCode
import com.ddiary.common.LogRecord
import com.ddiary.common.Logger
import com.ddiary.common.RedactedError
import com.ddiary.common.Severity
import com.ddiary.common.TraceId
import com.ddiary.domain.DomainError
import com.ddiary.domain.insulin.InsulinCatalogEntry
import kotlin.coroutines.cancellation.CancellationException

internal const val CUSTOM_INSULIN_NAME_MAX_LENGTH = 40
private val INSULIN_CATALOG_WRITE_FAILED = LogEventCode("diary.insulin_catalog_write_failed")

internal fun validateCustomInsulinName(name: String): CustomInsulinResult? = when {
    name.isEmpty() -> CustomInsulinResult.NameRequired
    name.length > CUSTOM_INSULIN_NAME_MAX_LENGTH -> CustomInsulinResult.NameTooLong
    else -> null
}

internal fun normalizedTiming(value: String?): String? = value?.trim()?.takeIf { it.isNotEmpty() }

internal fun List<InsulinCatalogEntry>.hasNameTaken(name: String, excludingId: String? = null): Boolean =
    any { it.id != excludingId && it.name.equals(name, ignoreCase = true) }

/**
 * Custom-insulin failures are logged once with the caller's `TraceId` and no values, and surface
 * as [DomainError.Storage]; cancellation and fatal [Error] are control flow, never logged
 * (ADR 0008 Decision 7 amendment; UI spec 0005).
 */
internal suspend fun <T> persistInsulinCatalog(
    traceId: TraceId,
    clock: Clock,
    logger: Logger,
    action: suspend () -> T,
): T {
    val result = runCatching { action() }
    val failure = result.exceptionOrNull()
    if (failure != null) {
        if (failure is CancellationException || failure is Error) throw failure
        logger.log(
            LogRecord(
                traceId = traceId,
                utcEpochMs = clock.nowUtcEpochMs(),
                severity = Severity.ERROR,
                eventCode = INSULIN_CATALOG_WRITE_FAILED,
                error = RedactedError.from(failure),
            ),
        )
        throw DomainError.Storage(failure)
    }
    return result.getOrThrow()
}
