package com.ddiary.diary

import com.ddiary.common.Clock
import com.ddiary.common.Logger
import com.ddiary.common.TraceId

/**
 * Forgets a remembered pen; doses already imported stay and the next read asks for the insulin again
 * (docs/specs/0004-diary.md section 2). Failures log once redacted as `diary.setting_write_failed` and
 * surface as `DomainError.Storage`.
 */
class ForgetPenUseCase(
    private val penRegistry: PenRegistry,
    private val clock: Clock,
    private val logger: Logger,
) {
    suspend operator fun invoke(serial: String, traceId: TraceId) {
        persistSetting(traceId, clock, logger) { penRegistry.forget(serial) }
    }
}
