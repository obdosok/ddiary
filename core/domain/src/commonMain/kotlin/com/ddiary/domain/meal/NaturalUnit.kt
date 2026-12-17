package com.ddiary.domain.meal

/**
 * Natural unit code for a meal component (see docs/specs/0001-core-domain.md).
 * Built-in codes are normalized to lower case; any other code is a user unit kept as typed but trimmed.
 */
@JvmInline
value class NaturalUnit private constructor(val code: String) {
    val isBuiltIn: Boolean
        get() = code in BUILT_IN_CODES

    companion object {
        private val BUILT_IN_CODES: Set<String> = setOf(
            "g",
            "ml",
            "piece",
            "slice",
            "portion",
            "cup",
            "bowl",
            "tsp",
            "tbsp",
        )

        val G: NaturalUnit = NaturalUnit("g")
        val ML: NaturalUnit = NaturalUnit("ml")
        val PIECE: NaturalUnit = NaturalUnit("piece")
        val SLICE: NaturalUnit = NaturalUnit("slice")
        val PORTION: NaturalUnit = NaturalUnit("portion")
        val CUP: NaturalUnit = NaturalUnit("cup")
        val BOWL: NaturalUnit = NaturalUnit("bowl")
        val TSP: NaturalUnit = NaturalUnit("tsp")
        val TBSP: NaturalUnit = NaturalUnit("tbsp")

        operator fun invoke(code: String): NaturalUnit = of(code)

        /** Returns a built-in or user unit for any non-blank code. */
        fun fromCode(code: String): NaturalUnit = of(code)

        private fun of(code: String): NaturalUnit {
            require(code.isNotBlank()) { "Natural unit code must be non-blank" }
            val trimmed = code.trim()
            val normalized = if (trimmed.lowercase() in BUILT_IN_CODES) trimmed.lowercase() else trimmed
            return NaturalUnit(normalized)
        }
    }
}
