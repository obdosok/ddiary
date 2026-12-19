package com.ddiary.platform.widget

import com.ddiary.common.Clock
import com.ddiary.common.IdGenerator
import com.ddiary.common.Logger
import com.ddiary.diary.GlucoseRepository
import com.ddiary.diary.SettingsRepository

/** Ports the widget reads through, wired by the composition root (docs/architecture.md section 2.4). */
data class WidgetDependencies(
    val glucoseRepository: GlucoseRepository,
    val settingsRepository: SettingsRepository,
    val clock: Clock,
    val idGenerator: IdGenerator,
    val logger: Logger,
    /** Called on every update, so a `full` extension follows the current reading (UI spec 0015). */
    val extension: suspend () -> WidgetExtension = { WidgetExtension.EMPTY },
)
