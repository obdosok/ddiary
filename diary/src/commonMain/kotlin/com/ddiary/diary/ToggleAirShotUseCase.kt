package com.ddiary.diary

import com.ddiary.common.TraceId

/**
 * Manual override of the air-shot flag on any saved insulin dose through the insulin edit path
 * (spec 3.1.3; docs/specs/0004-diary.md).
 */
class ToggleAirShotUseCase(private val insulinEntryService: InsulinEntryService) {
    suspend fun toggle(record: InsulinRecord, traceId: TraceId): InsulinRecord =
        insulinEntryService.edit(
            id = record.id,
            input = InsulinEdit(
                insulinId = record.insulinId,
                doseUnits = record.dose.units,
                eventTime = record.eventTime,
                injectionSite = record.injectionSite,
                injectionSide = record.injectionSide,
                isAirShot = !record.isAirShot,
            ),
            traceId = traceId,
        )
}
