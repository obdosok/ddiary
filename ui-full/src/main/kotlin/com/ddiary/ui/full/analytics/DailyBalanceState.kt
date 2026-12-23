package com.ddiary.ui.full.analytics

data class DailyBalanceState(
    val model: DailyBalanceModel? = null,
    val loading: Boolean = true,
    val error: Boolean = false,
)
