package com.ddiary.ui.screen.home

/**
 * Formatted Home stat-tile values; null means the loading placeholder or no dose (spec 0013).
 * [meal] is null when there is no active meal; its [HomeMealTileUi.carbsText] is null when an
 * imported meal has no carbs, which the tile shows as "Carbs not set" and never as "0 g".
 */
data class HomeTilesUi(
    val insulinDoseText: String?,
    val insulinAge: HomeAge?,
    val insulinLast24hText: String?,
    val insulinDosePluralCount: Int?,
    val insulinLast24hPluralCount: Int?,
    val meal: HomeMealTileUi? = null,
)
