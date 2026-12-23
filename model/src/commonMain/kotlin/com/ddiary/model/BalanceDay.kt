package com.ddiary.model

data class BalanceDay(
    val epochDay: Long,
    val isfMgDlPerU: Double?,
    val drop: BalanceDrop?,
    val bolusUnits: Double,
    val basalUnits: Double,
    val medianMgDlPerU: Double? = null,
)
