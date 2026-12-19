package com.ddiary.diary

import com.ddiary.common.Clock
import com.ddiary.common.Logger
import com.ddiary.common.TraceId
import com.ddiary.domain.insulin.AirShotWindow

/**
 * Write path for the air-shot window setting; failures log once redacted as
 * `diary.setting_write_failed` and surface as `DomainError.Storage` (docs/specs/0004-diary.md section 3).
 */
class SetAirShotWindowUseCase(
    private val repository: SettingsRepository,
    private val clock: Clock,
    private val logger: Logger,
) {
    suspend operator fun invoke(window: AirShotWindow, traceId: TraceId) {
        persistSetting(traceId, clock, logger) { repository.setAirShotWindowMinutes(window.minutes) }
    }
}
