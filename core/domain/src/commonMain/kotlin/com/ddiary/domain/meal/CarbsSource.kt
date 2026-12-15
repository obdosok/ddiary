package com.ddiary.domain.meal

/** Where a meal's source-reported carbohydrate grams came from (docs/specs/0001-core-domain.md). */
enum class CarbsSource(val code: String) {
    MANUAL("manual"),
    PRESET("preset"),
    LLM("llm"),
    ANCHOR("anchor"),
    ;

    companion object {
        private val byCode: Map<String, CarbsSource> = entries.associateBy { it.code }

        /** Unknown codes (for example "portion-scaled") map to not recorded (`null`). */
        fun fromCode(code: String): CarbsSource? = byCode[code.trim().lowercase()]
    }
}
