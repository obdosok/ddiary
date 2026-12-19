package com.ddiary.platform.background

import com.ddiary.common.Clock
import com.ddiary.common.IdGenerator
import com.ddiary.common.Logger

/**
 * @property isTypeAllowed whether the app currently may use a foreground type (for example
 * `BLUETOOTH_CONNECT` granted for [ForegroundType.CONNECTED_DEVICE]); a type that is not allowed
 * is left out and its jobs do not run.
 * @property isEnabled the user's "Background updates" setting, checked when the device boots.
 */
data class BackgroundSetup(
    val jobs: List<BackgroundJob>,
    val content: OngoingNotificationContent,
    val channelName: String,
    val logger: Logger,
    val clock: Clock,
    val ids: IdGenerator,
    val isTypeAllowed: (ForegroundType) -> Boolean = { true },
    val isEnabled: () -> Boolean = { true },
)
