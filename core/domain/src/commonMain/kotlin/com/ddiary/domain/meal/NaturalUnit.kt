package com.ddiary.domain.meal

/** Canonical English natural unit codes for meal components (see docs/specs/0001-core-domain.md). */
enum class NaturalUnit(val code: String) {
    G("g"),
    ML("ml"),
    TSP("tsp"),
    TBSP("tbsp"),
    CUP("cup"),
    PIECE("piece"),
    SLICE("slice"),
    BOWL("bowl"),
    ;

    companion object {
        private val byCode: Map<String, NaturalUnit> = entries.associateBy { it.code }

        fun fromCode(code: String): NaturalUnit? = byCode[code.trim().lowercase()]
    }
}
