package com.ddiary.ui.full.settings

import com.ddiary.insights.AlertSettings

/**
 * The pickers of UI spec 0017 section 2. Each offers only values [AlertSettings] accepts, so a choice
 * can never be out of range; `null` is "off" and sound uses 0 for sound and 1 for vibration only. The choices are
 * written as minutes (hours for the high re-alert) so the lists stay readable; a 0 marks "off" where [zeroIsOff].
 */
enum class AlertPicker(choices: String, zeroIsOff: Boolean = false) {
    LOW_REALERT("0 5 10 15 20 30 45 60", zeroIsOff = true),
    RESCUE_PAUSE("5 10 15 20 30 45"),
    PERSISTENT_LOW("10 15 20 25 30 45 60"),
    HIGH_DELAY("0 15 30 45 60"),
    HIGH_REALERT("0 60 120 180", zeroIsOff = true),
    NO_DATA("15 20 30 45 60"),
    SOUND("0 1"),
    ;

    val options: List<Int?> = choices.split(' ').map { it.toInt() }.map { if (zeroIsOff && it == 0) null else it }

    fun current(settings: AlertSettings): Int? = when (this) {
        LOW_REALERT -> settings.lowRealertMinutes
        RESCUE_PAUSE -> settings.rescuePauseMinutes
        PERSISTENT_LOW -> settings.persistentLowMinutes
        HIGH_DELAY -> settings.highFirstAlertDelayMinutes
        HIGH_REALERT -> settings.highRealertMinutes
        NO_DATA -> settings.noDataMinutes
        SOUND -> if (settings.vibrationOnly) 1 else 0
    }

    /** Returns [settings] with only this picker's field changed; a value outside [options] is ignored. */
    fun apply(settings: AlertSettings, value: Int?): AlertSettings {
        if (value !in options) return settings
        return when (this) {
            LOW_REALERT -> settings.copy(lowRealertMinutes = value)
            RESCUE_PAUSE -> settings.copy(rescuePauseMinutes = value)
            PERSISTENT_LOW -> settings.copy(persistentLowMinutes = checkNotNull(value))
            HIGH_DELAY -> settings.copy(highFirstAlertDelayMinutes = checkNotNull(value))
            HIGH_REALERT -> settings.copy(highRealertMinutes = value)
            NO_DATA -> settings.copy(noDataMinutes = checkNotNull(value))
            SOUND -> settings.copy(vibrationOnly = value == 1)
        }
    }
}

/** The rescue-pause minutes a freshly switched-on pause starts with (UI spec 0017 section 2). */
internal const val DEFAULT_RESCUE_PAUSE_MINUTES = 20
