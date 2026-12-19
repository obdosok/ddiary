package com.ddiary.platform.background

internal fun interface ForegroundHost {
    /** Enters the foreground, or updates it when already there, with [typeMask] and [content]. */
    fun show(typeMask: Int, content: OngoingNotification)
}
