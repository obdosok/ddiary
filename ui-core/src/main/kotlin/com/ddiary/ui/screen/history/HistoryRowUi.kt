package com.ddiary.ui.screen.history

import com.ddiary.diary.PhotoRef
import com.ddiary.ui.component.TimelineRecordKind

data class HistoryRowUi(
    val id: String,
    val kind: TimelineRecordKind,
    val title: String,
    val subtitle: String,
    val eventTimeText: String,
    val isOutOfRange: Boolean = false,
    val editable: Boolean = true,
    /** The meal's cover photo, the first in capture order (UI spec 0004). */
    val photoRef: PhotoRef? = null,
    /** Set for an activity session row; routes the tap to the editor or the read-only details. */
    val activity: HistoryActivityUi? = null,
)
