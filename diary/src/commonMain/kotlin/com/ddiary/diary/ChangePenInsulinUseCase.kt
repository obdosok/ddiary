package com.ddiary.diary

import com.ddiary.common.Clock
import com.ddiary.common.Logger
import com.ddiary.common.TraceId
import kotlinx.coroutines.flow.first

/**
 * Points a remembered pen at another visible catalog insulin (Settings → NFC pens; docs/specs/0004-diary.md
 * section 2). Doses already imported keep their insulin. Failures log once redacted as
 * `diary.setting_write_failed` and surface as `DomainError.Storage`.
 */
class ChangePenInsulinUseCase(
    private val penRegistry: PenRegistry,
    private val catalogRepository: InsulinCatalogRepository,
    private val clock: Clock,
    private val logger: Logger,
) {
    suspend operator fun invoke(serial: String, insulinId: String, traceId: TraceId): ChangePenInsulinResult =
        persistSetting(traceId, clock, logger) {
            val available = catalogRepository.observeEntries().first()
                .any { entry -> entry.id == insulinId && !entry.isHidden }
            if (available) {
                penRegistry.changeInsulin(serial, insulinId)
                ChangePenInsulinResult.Changed
            } else {
                ChangePenInsulinResult.InsulinNotAvailable
            }
        }
}
