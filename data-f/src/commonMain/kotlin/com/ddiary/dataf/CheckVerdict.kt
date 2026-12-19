package com.ddiary.dataf

/**
 * Verdict of one fingerstick check against the factory curve (docs/specs/0010-calibration.md items 3-5).
 * [code] is the stored value of `calibration_check.verdict` (docs/specs/0009-data-f.md item 3a).
 */
enum class CheckVerdict(val code: String) {
    PENDING("pending"),
    USED("used"),
    FAST_CHANGE("fast_change"),
    NO_SENSOR_DATA("no_sensor_data"),
    TOO_FAR("too_far"),
    ;

    companion object {
        fun fromCode(code: String): CheckVerdict = entries.first { it.code == code }
    }
}
