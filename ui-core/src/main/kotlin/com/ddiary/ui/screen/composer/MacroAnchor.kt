package com.ddiary.ui.screen.composer

/** The unit grams and exact per-unit macros the macros were entered for; grams edits scale from here (D185). */
data class MacroAnchor(
    val grams: Double,
    val carbs: Double?,
    val protein: Double?,
    val fat: Double?,
    val sugars: Double? = null,
)
