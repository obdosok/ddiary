package com.ddiary.ui.screen.composer

/** What a result row shows: [title] with the [highlight] match in bold, a meta line, carbs on the right. */
internal data class SuggestionRowContent(
    val title: String,
    val subtitle: String?,
    val highlight: String = "",
    val trailing: String? = null,
)
