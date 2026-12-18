package com.ddiary.ui.screen.settings

import com.ddiary.common.Clock
import com.ddiary.common.IdGenerator
import com.ddiary.common.Logger
import com.ddiary.diary.AiAccess
import com.ddiary.diary.SettingsRepository

/** Collaborators of the AI settings state holder (UI spec 0005 section 9). */
data class AiSettingsDependencies(
    val settings: SettingsRepository,
    val access: AiAccess,
    val idGenerator: IdGenerator,
    val clock: Clock,
    val logger: Logger,
)
