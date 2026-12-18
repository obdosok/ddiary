package com.ddiary.platform.keystore

import com.ddiary.common.Clock
import com.ddiary.common.IdGenerator
import com.ddiary.common.LogEventCode
import com.ddiary.common.LogRecord
import com.ddiary.common.Logger
import com.ddiary.common.RedactedError
import com.ddiary.common.SecretStoreError
import com.ddiary.common.SecretStoreResult
import com.ddiary.common.Severity
import com.ddiary.common.TraceId

/** Event codes only: no secret value, blob bytes, or file path ever reaches a record. */
internal class SecretStoreLog(
    private val logger: Logger,
    private val clock: Clock,
    private val idGenerator: IdGenerator,
) {
    fun unreadable() = log(Severity.WARN, UNREADABLE, null)

    fun failure(kind: SecretStoreError, error: Throwable): SecretStoreResult.Failure {
        val code = if (kind == SecretStoreError.STORAGE_FAILED) STORAGE_FAILED else UNEXPECTED
        log(Severity.ERROR, code, RedactedError.from(error))
        return SecretStoreResult.Failure(kind)
    }

    private fun log(severity: Severity, code: String, error: RedactedError?) {
        logger.log(
            LogRecord(
                traceId = TraceId(idGenerator.nextId()),
                utcEpochMs = clock.nowUtcEpochMs(),
                severity = severity,
                eventCode = LogEventCode(code),
                error = error,
            ),
        )
    }

    private companion object {
        const val UNREADABLE = "keystore.secret_unreadable"
        const val STORAGE_FAILED = "keystore.storage_failed"
        const val UNEXPECTED = "keystore.unexpected_failure"
    }
}
