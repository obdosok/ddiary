package com.ddiary.diary

import com.ddiary.domain.meal.MealComponent

/**
 * A pinned component or whole meal read from [FavouriteRepository]; [name] is the component name
 * or the meal text (or the component names joined with `, ` when the meal text is blank),
 * [components] stay unscaled with [portionFactor], and the list is ordered newest [pinnedAtMs]
 * first (docs/specs/0003-core-data.md item 4a; docs/specs/0004-diary.md).
 */
data class Favourite(
    val kind: FavouriteKind,
    val name: String,
    val components: List<MealComponent>,
    val portionFactor: Double = 1.0,
    val pinnedAtMs: Long,
) {
    init {
        require(name.isNotBlank()) { "Favourite name must be non-blank" }
    }

    companion object {
        /**
         * Matching key for a favourite name: trimmed and lower-cased in Kotlin so Cyrillic and
         * other Unicode names fold correctly (never SQLite `LOWER`; docs/specs/0003-core-data.md item 4a).
         */
        fun nameKey(name: String): String = name.trim().lowercase()
    }
}
