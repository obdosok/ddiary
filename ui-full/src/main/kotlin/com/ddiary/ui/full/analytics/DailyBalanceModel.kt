package com.ddiary.ui.full.analytics

sealed interface DailyBalanceModel {
    data object NoCarbFactor : DailyBalanceModel

    /** [days] are consecutive dates, oldest first. */
    data class Series(val days: List<DailyBalancePoint>) : DailyBalanceModel
}
