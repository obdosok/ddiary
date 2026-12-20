package com.ddiary.domain.activity

/** Per-minute activity measure; [code] is persisted (docs/specs/0003-core-data.md table 6). */
enum class ActivityMetric(val code: String) {
    HEART_RATE("heart_rate"),
    STEPS("steps"),
    ;

    companion object {
        private val byCode: Map<String, ActivityMetric> = entries.associateBy { it.code }

        fun fromCode(code: String): ActivityMetric? = byCode[code]
    }
}
