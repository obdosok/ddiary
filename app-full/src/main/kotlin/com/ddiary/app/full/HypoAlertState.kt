package com.ddiary.app.full

import com.ddiary.insights.AlertCommand
import com.ddiary.insights.AlertKind

/**
 * Whether a low glucose alert is raised and not yet cleared or acknowledged, for the watch feed's `hypoAlert`
 * (spec 8.2, D251). Only an acknowledgement of the current post ends it: post ids restart with the process, so an
 * id left over from an earlier process says nothing about the posts after it.
 */
internal class HypoAlertState {
    private var activePostId: Long? = null

    val isActive: Boolean
        @Synchronized get() = activePostId != null

    @Synchronized
    fun onCommand(command: AlertCommand) {
        if (command.kind != AlertKind.LOW) return
        when (command) {
            is AlertCommand.Post -> activePostId = command.postId
            is AlertCommand.Clear -> activePostId = null
        }
    }

    @Synchronized
    fun onAcknowledged(kind: AlertKind, postId: Long) {
        if (kind == AlertKind.LOW && activePostId == postId) activePostId = null
    }
}
