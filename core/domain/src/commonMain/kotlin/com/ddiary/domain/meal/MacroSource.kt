package com.ddiary.domain.meal

/** Where a meal component's macros first came from (docs/specs/0001-core-domain.md). */
enum class MacroSource(val code: String) {
    MANUAL("manual"),
    HISTORY("history"),
    LIBRARY("library"),
    BARCODE("barcode"),
    LLM("llm"),
    LABEL("label"),
    ;

    companion object {
        private val byCode: Map<String, MacroSource> = entries.associateBy { it.code }

        fun fromCode(code: String): MacroSource? = byCode[code.trim().lowercase()]
    }
}
