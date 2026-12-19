package com.ddiary.platform.background

import kotlinx.coroutines.flow.Flow

/** The app supplies the text, the module only renders it (ADR 0009 Decision 5). */
interface OngoingNotificationContent {
    /** Shown the moment the service enters the foreground, before [updates] emits. */
    val initial: OngoingNotification

    val updates: Flow<OngoingNotification>
}
