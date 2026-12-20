package com.ddiary.domain.activity

/** Self-reported or source-reported effort of a session; [code] is persisted (docs/specs/0003-core-data.md table 6). */
enum class ActivityIntensity(val code: String) {
    LIGHT("light"),
    MODERATE("moderate"),
    VIGOROUS("vigorous"),
    ;

    companion object {
        private val byCode: Map<String, ActivityIntensity> = entries.associateBy { it.code }

        fun fromCode(code: String): ActivityIntensity? = byCode[code]
    }
}
