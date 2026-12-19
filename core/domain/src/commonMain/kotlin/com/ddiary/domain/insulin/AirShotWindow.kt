package com.ddiary.domain.insulin

/**
 * The air-shot detection window in minutes: 1, 2, 3, or 5, 2 by default
 * (docs/specs/0004-diary.md section 3; spec 3.1.3).
 */
data class AirShotWindow(val minutes: Int) {
    init {
        require(minutes in ALLOWED_MINUTES) {
            "Air-shot window must be 1, 2, 3, or 5 minutes"
        }
    }

    companion object {
        private val ALLOWED_MINUTES = setOf(1, 2, 3, 5)

        val DEFAULT = AirShotWindow(2)

        /** Returns the matching window, or `null` for a value outside 1, 2, 3, 5. */
        fun fromMinutes(minutes: Int): AirShotWindow? = if (minutes in ALLOWED_MINUTES) AirShotWindow(minutes) else null
    }
}
