package com.ddiary.ui.screen.composer

/** The confirmation the delete dialog shows for the session [sessionId]. */
data class ActivityDeleteRequest(val sessionId: String, val prompt: DeleteRecordPrompt.Activity)
