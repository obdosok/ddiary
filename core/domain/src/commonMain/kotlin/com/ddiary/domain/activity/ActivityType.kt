package com.ddiary.domain.activity

/** Kind of an exercise session; [code] is persisted (docs/spec.md#35-physical-activity-level-a). */
enum class ActivityType(val code: String) {
    WALKING("walking"),
    RUNNING("running"),
    CYCLING("cycling"),
    SWIMMING("swimming"),
    STRENGTH("strength"),
    INTERVAL("interval"),
    OTHER("other"),
    ;

    companion object {
        private val byCode: Map<String, ActivityType> = entries.associateBy { it.code }

        fun fromCode(code: String): ActivityType? = byCode[code]
    }
}
