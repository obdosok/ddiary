package com.ddiary.ui.screen.home

import com.ddiary.common.Clock
import com.ddiary.common.IdGenerator
import com.ddiary.common.Logger
import com.ddiary.diary.BasalReminderUseCase
import com.ddiary.diary.ObserveHomeUseCase
import com.ddiary.diary.ObserveInsulinCatalogUseCase
import com.ddiary.ui.time.LocalDateTimeConverter

/**
 * Collaborators of the Home screen, grouped so every port is still built by the composition root
 * (docs/specs/0006-ui-core.md, ADR 0007).
 */
data class HomeDependencies(
    val observeHome: ObserveHomeUseCase,
    val basalReminder: BasalReminderUseCase,
    val observeInsulinCatalog: ObserveInsulinCatalogUseCase,
    val idGenerator: IdGenerator,
    val logger: Logger,
    val clock: Clock,
    val localDateTimeConverter: LocalDateTimeConverter,
)
