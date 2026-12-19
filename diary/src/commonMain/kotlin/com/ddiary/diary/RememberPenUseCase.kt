package com.ddiary.diary

import com.ddiary.common.Clock
import com.ddiary.common.Logger
import com.ddiary.common.TraceId

/**
 * Remembers an NFC pen with the catalog insulin the user chose for it (New pen sheet, spec 3.1.2;
 * docs/specs/0004-diary.md section 2). Failures log once redacted as `diary.setting_write_failed`
 * and surface as `DomainError.Storage`.
 */
class RememberPenUseCase(
    private val penRegistry: PenRegistry,
    private val clock: Clock,
    private val logger: Logger,
) {
    suspend operator fun invoke(serial: String, model: String, insulinId: String, traceId: TraceId) {
        persistSetting(traceId, clock, logger) {
            penRegistry.remember(
                RememberedPen(
                    serial = serial,
                    model = model,
                    insulinId = insulinId,
                    lastReadUtcMs = clock.nowUtcEpochMs(),
                ),
            )
        }
    }
}
