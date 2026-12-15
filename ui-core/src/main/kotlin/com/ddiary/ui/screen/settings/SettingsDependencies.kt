package com.ddiary.ui.screen.settings

import com.ddiary.common.IdGenerator
import com.ddiary.diary.ObserveDisplayUnitUseCase
import com.ddiary.diary.UpdateDisplayUnitUseCase

/**
 * Collaborators of the Settings screen, grouped so every port is still built by the composition
 * root (docs/specs/0006-ui-core.md, ADR 0007).
 */
data class SettingsDependencies(
    val observeDisplayUnit: ObserveDisplayUnitUseCase,
    val updateDisplayUnit: UpdateDisplayUnitUseCase,
    val idGenerator: IdGenerator,
)
