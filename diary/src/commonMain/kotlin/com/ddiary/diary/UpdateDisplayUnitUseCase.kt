package com.ddiary.diary

import com.ddiary.common.Clock
import com.ddiary.common.Logger
import com.ddiary.common.TraceId
import com.ddiary.domain.glucose.DisplayUnit

/**
 * Write path for the display-unit setting: a failed write is logged once with the caller's
 * `TraceId` and no values, and surfaces as [com.ddiary.domain.DomainError.Storage] (ADR 0008;
 * UI spec 0005).
 */
class UpdateDisplayUnitUseCase(
    private val repository: SettingsRepository,
    private val clock: Clock,
    private val logger: Logger,
) {
    suspend operator fun invoke(unit: DisplayUnit, traceId: TraceId) {
        persistSetting(traceId, clock, logger) { repository.setDisplayUnit(unit) }
    }
}
