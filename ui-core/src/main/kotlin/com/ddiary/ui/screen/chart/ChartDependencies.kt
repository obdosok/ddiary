package com.ddiary.ui.screen.chart

import com.ddiary.common.Clock
import com.ddiary.common.IdGenerator
import com.ddiary.common.Logger
import com.ddiary.diary.ObserveChartWindowUseCase
import com.ddiary.diary.ObserveDisplayUnitUseCase
import com.ddiary.diary.ObserveGlucoseReadingsUseCase
import com.ddiary.ui.time.LocalDateTimeConverter

/**
 * Collaborators of the chart state holder, grouped so every port is still built by the composition
 * root (docs/specs/0006-ui-core.md, ADR 0007).
 */
data class ChartDependencies(
    val observeChartWindow: ObserveChartWindowUseCase,
    val observeReadings: ObserveGlucoseReadingsUseCase,
    val observeDisplayUnit: ObserveDisplayUnitUseCase,
    val idGenerator: IdGenerator,
    val logger: Logger,
    val clock: Clock,
    val localDateTimeConverter: LocalDateTimeConverter,
)
