package com.ddiary.app.store

import com.ddiary.diary.GlucoseEntryService
import com.ddiary.diary.GlucoseRepository
import com.ddiary.diary.ObserveGlucoseReadingsUseCase
import com.ddiary.platform.logging.LoggingComponents
import com.ddiary.ui.screen.manualglucose.ManualGlucoseDependencies
import com.ddiary.ui.time.DeviceZoneLocalDateTimeConverter
import java.time.ZoneId

/**
 * Assembles the EP01 manual glucose slice around one repository and the process logging ports, so
 * the entry service and the observation use-case cannot diverge and no second logger is built
 * (docs/architecture.md Section 6; ADR 0007; journal D105).
 */
internal fun manualGlucoseDependencies(
    repository: GlucoseRepository,
    logging: LoggingComponents,
    zoneId: ZoneId,
): ManualGlucoseDependencies = ManualGlucoseDependencies(
    entryService = GlucoseEntryService(
        repository = repository,
        clock = logging.clock,
        idGenerator = logging.idGenerator,
        logger = logging.logger,
    ),
    observeReadings = ObserveGlucoseReadingsUseCase(repository),
    idGenerator = logging.idGenerator,
    logger = logging.logger,
    clock = logging.clock,
    localDateTimeConverter = DeviceZoneLocalDateTimeConverter(zoneId),
)
