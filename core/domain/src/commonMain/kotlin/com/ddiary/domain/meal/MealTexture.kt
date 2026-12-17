package com.ddiary.domain.meal

/** Texture of a meal component; `null` means unknown, never a default (docs/specs/0001-core-domain.md). */
enum class MealTexture(val code: String) {
    LIQUID("liquid"),
    SOFT("soft"),
    SOLID("solid"),
    ;

    companion object {
        private val byCode: Map<String, MealTexture> = entries.associateBy { it.code }

        fun fromCode(code: String): MealTexture? = byCode[code.trim().lowercase()]
    }
}
