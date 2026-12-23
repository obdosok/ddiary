package com.ddiary.ui.full.analytics

/** What the daily-balance ISF card needs from the stack; the live adapter is in `:app-full`, tests use a fake. */
interface DailyBalancePort {
    /** The series of the ended days; throws when it cannot be read. */
    suspend fun load(): DailyBalanceModel
}
