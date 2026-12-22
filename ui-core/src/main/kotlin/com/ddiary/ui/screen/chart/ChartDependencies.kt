package com.ddiary.ui.screen.chart

import com.ddiary.common.Clock
import com.ddiary.common.IdGenerator
import com.ddiary.common.Logger
import com.ddiary.diary.GlucoseRepository
import com.ddiary.diary.ObserveActivityWindowUseCase
import com.ddiary.diary.ObserveChartWindowUseCase
import com.ddiary.diary.ObserveDisplayUnitUseCase
import com.ddiary.diary.ObserveSleepWindowUseCase
import com.ddiary.ui.time.LocalDateTimeConverter

/**
 * Collaborators of the chart state holder, grouped so every port is still built by the composition
 * root (docs/specs/0006-ui-core.md, ADR 0007). [observeSleepWindow] defaults to an empty sleep source until the
 * apps pass a real one (T11.62); without it the fullscreen chart shows no sleep strip.
 */
data class ChartDependencies(
    val observeChartWindow: ObserveChartWindowUseCase,
    val glucoseRepository: GlucoseRepository,
    val observeDisplayUnit: ObserveDisplayUnitUseCase,
    val observeActivityWindow: ObserveActivityWindowUseCase,
    val idGenerator: IdGenerator,
    val logger: Logger,
    val clock: Clock,
    val localDateTimeConverter: LocalDateTimeConverter,
    val observeSleepWindow: ObserveSleepWindowUseCase = ObserveSleepWindowUseCase(EmptySleepRepository),
)
