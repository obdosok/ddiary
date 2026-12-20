package com.ddiary.ui.screen.composer

import com.ddiary.diary.ActivityEntryService
import com.ddiary.diary.ActivityRepository

/**
 * Activity write path and the read of one session for the editor
 * (docs/specs/ui/0018-activity-band-and-manual-activity.md).
 */
data class ComposerActivityPorts(
    val entryService: ActivityEntryService,
    val repository: ActivityRepository,
)
