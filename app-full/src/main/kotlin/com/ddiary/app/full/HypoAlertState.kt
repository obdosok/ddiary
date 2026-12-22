package com.ddiary.app.full

import com.ddiary.insights.AlertCommand
import com.ddiary.insights.AlertKind

/**
 * Whether a low glucose alert is posted and not yet cleared or acknowledged, for the watch feed's `hypoAlert`
 * (spec 8.2, D251). Only delivered commands count; an acknowledgement of an older post never ends a newer one,
 * and one that arrives before its post is recorded still wins.
 */
internal class HypoAlertState {
    private var activePostId: Long? = null
    private var acknowledgedUpTo = NONE

    val isActive: Boolean
        @Synchronized get() = activePostId != null

    @Synchronized
    fun onDelivered(command: AlertCommand) {
        if (command.kind != AlertKind.LOW) return
        when (command) {
            is AlertCommand.Post -> if (command.postId > acknowledgedUpTo) activePostId = command.postId
            is AlertCommand.Clear -> activePostId = null
        }
    }

    @Synchronized
    fun onAcknowledged(kind: AlertKind, postId: Long) {
        if (kind != AlertKind.LOW) return
        acknowledgedUpTo = maxOf(acknowledgedUpTo, postId)
        if (activePostId == postId) activePostId = null
    }

    private companion object {
        const val NONE = -1L
    }
}
