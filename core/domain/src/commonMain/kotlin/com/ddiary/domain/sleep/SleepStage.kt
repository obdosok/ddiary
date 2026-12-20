package com.ddiary.domain.sleep

/** Stage of a sleep session span; [code] is persisted (docs/specs/0003-core-data.md table 7). */
enum class SleepStage(val code: String) {
    AWAKE("awake"),
    LIGHT("light"),
    DEEP("deep"),
    REM("rem"),
    SLEEPING("sleeping"),
    OUT_OF_BED("out_of_bed"),
    UNKNOWN("unknown"),
    ;

    companion object {
        private val byCode: Map<String, SleepStage> = entries.associateBy { it.code }

        fun fromCode(code: String): SleepStage? = byCode[code]
    }
}
