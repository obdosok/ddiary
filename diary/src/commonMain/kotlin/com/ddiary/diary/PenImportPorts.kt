package com.ddiary.diary

/**
 * The pen registry and the settings port that `InsulinEntryService.importPenScan` reads and
 * updates (docs/specs/0004-diary.md section 2).
 */
data class PenImportPorts(val penRegistry: PenRegistry, val settingsRepository: SettingsRepository)
