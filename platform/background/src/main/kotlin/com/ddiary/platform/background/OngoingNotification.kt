package com.ddiary.platform.background

data class OngoingNotification(
    val title: String,
    val text: String,
    val showOnLockScreen: Boolean,
    val publicTitle: String,
)
