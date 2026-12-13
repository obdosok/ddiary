package com.ddiary.ui.screen.manualglucose

import com.ddiary.common.Clock
import com.ddiary.common.IdGenerator
import com.ddiary.common.Logger
import com.ddiary.diary.GlucoseEntryService
import com.ddiary.diary.ObserveGlucoseReadingsUseCase
import com.ddiary.ui.time.LocalDateTimeConverter

/**
 * Collaborators of the Manual Glucose screen, grouped as one immutable parameter object while every
 * port is still constructed by the composition root (docs/specs/0006-ui-core.md).
 */
data class ManualGlucoseDependencies(
    val entryService: GlucoseEntryService,
    val observeReadings: ObserveGlucoseReadingsUseCase,
    val idGenerator: IdGenerator,
    val logger: Logger,
    val clock: Clock,
    val localDateTimeConverter: LocalDateTimeConverter,
)
