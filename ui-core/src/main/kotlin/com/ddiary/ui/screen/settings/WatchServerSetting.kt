package com.ddiary.ui.screen.settings

/** The Watch server row (UI spec 0015 section 2): the device preference and what the server reports. */
data class WatchServerSetting(
    val enabled: Boolean = false,
    val port: Int = DEFAULT_WATCH_PORT,
    val status: WatchServerStatus = WatchServerStatus.OFF,
)

const val DEFAULT_WATCH_PORT = 29863
const val MIN_WATCH_PORT = 1024
const val MAX_WATCH_PORT = 65535

/** The port a typed field value stands for, or null when it is not a number in 1024..65535. */
fun parseWatchPort(text: String): Int? = text.trim().toIntOrNull()?.takeIf { it in MIN_WATCH_PORT..MAX_WATCH_PORT }
