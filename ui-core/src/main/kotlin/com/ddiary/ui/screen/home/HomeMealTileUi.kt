package com.ddiary.ui.screen.home

/** Meal tile values: [carbsText] is null when an imported meal has no carbs ("Carbs not set"). */
data class HomeMealTileUi(
    val id: String,
    val carbsText: String?,
    val age: HomeAge,
)
