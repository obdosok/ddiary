package com.ddiary.diary

import com.ddiary.domain.insulin.AirShotWindow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** Read entry point for the air-shot window setting (docs/specs/0004-diary.md section 3). */
class ObserveAirShotWindowUseCase(private val repository: SettingsRepository) {
    operator fun invoke(): Flow<AirShotWindow> = repository.observeAirShotWindowMinutes().map { minutes ->
        // The settings CHECK allows only 1, 2, 3, 5; a corrupted file falls back to the default
        // (docs/specs/0003-core-data.md item 5b).
        AirShotWindow.fromMinutes(minutes) ?: AirShotWindow.DEFAULT
    }
}
