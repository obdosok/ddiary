package com.ddiary.app.store

import com.ddiary.common.LocalOffsetResolver
import com.ddiary.diary.BasalReminderUseCase
import com.ddiary.diary.BasalScheduleRepository
import com.ddiary.diary.InsulinRepository
import com.ddiary.diary.ObserveBasalScheduleUseCase
import com.ddiary.diary.SaveBasalScheduleUseCase
import com.ddiary.platform.logging.LoggingComponents

/** Shares one basal schedule repository and the process logging ports across the basal use cases (ADR 0007). */
data class BasalSlice(
    val observeBasalSchedule: ObserveBasalScheduleUseCase,
    val saveBasalSchedule: SaveBasalScheduleUseCase,
    val basalReminder: BasalReminderUseCase,
)

internal fun basalSlice(
    repository: BasalScheduleRepository,
    insulinRepository: InsulinRepository,
    logging: LoggingComponents,
    offsetResolver: LocalOffsetResolver,
): BasalSlice = BasalSlice(
    observeBasalSchedule = ObserveBasalScheduleUseCase(repository),
    saveBasalSchedule = SaveBasalScheduleUseCase(
        repository = repository,
        clock = logging.clock,
        logger = logging.logger,
    ),
    basalReminder = BasalReminderUseCase(
        scheduleRepository = repository,
        insulinRepository = insulinRepository,
        clock = logging.clock,
        offsetResolver = offsetResolver,
    ),
)
