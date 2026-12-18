package com.ddiary.diary

/**
 * One "Usually together with ..." row: a [name] that co-occurred with the added names in [count] past baskets;
 * [component] is its last known amount, which a tap appends to the form (docs/specs/0004-diary.md, D183).
 */
data class TogetherSuggestion(
    val name: String,
    val count: Int,
    val component: RepeatComponent,
)
