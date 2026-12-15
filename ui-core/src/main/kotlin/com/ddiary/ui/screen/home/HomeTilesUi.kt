package com.ddiary.ui.screen.home

/** Formatted Home stat-tile values; null means the loading placeholder or no dose (spec 0013). */
data class HomeTilesUi(
    val insulinDoseText: String?,
    val insulinAge: HomeAge?,
    val insulinLast24hText: String?,
    val insulinDosePluralCount: Int?,
    val insulinLast24hPluralCount: Int?,
)
