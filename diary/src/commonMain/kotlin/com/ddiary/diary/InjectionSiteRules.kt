package com.ddiary.diary

import com.ddiary.common.Clock
import com.ddiary.common.LogEventCode
import com.ddiary.common.LogRecord
import com.ddiary.common.Logger
import com.ddiary.common.RedactedError
import com.ddiary.common.Severity
import com.ddiary.common.TraceId
import com.ddiary.domain.DomainError
import kotlin.coroutines.cancellation.CancellationException

internal const val CUSTOM_INJECTION_SITE_NAME_MAX_LENGTH = 40
private val INJECTION_SITE_WRITE_FAILED = LogEventCode("diary.injection_site_write_failed")

internal fun validateCustomSiteName(name: String): CustomSiteResult? = when {
    name.isEmpty() -> CustomSiteResult.NameRequired
    name.length > CUSTOM_INJECTION_SITE_NAME_MAX_LENGTH -> CustomSiteResult.NameTooLong
    else -> null
}

internal fun List<CustomInjectionSite>.hasSiteNameTaken(
    name: String,
    excludingId: String? = null,
): Boolean = any { it.id != excludingId && it.name.equals(name, ignoreCase = true) }

/** Logs site storage failures once redacted without values; cancellation and [Error] are rethrown (ADR 0008). */
internal suspend fun <T> persistInjectionSite(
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
                eventCode = INJECTION_SITE_WRITE_FAILED,
                error = RedactedError.from(failure),
            ),
        )
        throw DomainError.Storage(failure)
    }
    return result.getOrThrow()
}
