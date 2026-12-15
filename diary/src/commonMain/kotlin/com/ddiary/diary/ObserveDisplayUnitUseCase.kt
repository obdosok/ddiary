package com.ddiary.diary

import com.ddiary.domain.glucose.DisplayUnit
import kotlinx.coroutines.flow.Flow

/**
 * Read entry point for the display-unit setting; the repository port owns persistence and the
 * observed updates (docs/specs/0004-diary.md; docs/specs/ui/0005-settings-and-basal-reminder.md).
 */
class ObserveDisplayUnitUseCase(private val repository: SettingsRepository) {
    operator fun invoke(): Flow<DisplayUnit> = repository.observeDisplayUnit()
}
