package com.ddiary.ui.full.analytics

import java.time.LocalDate
import kotlinx.coroutines.awaitCancellation

internal val FIRST_DAY: LocalDate = LocalDate.of(2026, 9, 12)

/** 90 days at 36.0364 mg/dL per U (2.0 mmol/L), from the 46th at 18.0182 (1.0); medians from the fifth day. */
internal fun series(validDays: Int = 90): DailyBalanceModel.Series = DailyBalanceModel.Series(
    (0 until 90).map { index ->
        val value = if (index < 45) 36.0364 else 18.0182
        val valid = index < validDays
        DailyBalancePoint(
            date = FIRST_DAY.plusDays(index.toLong()),
            isfMgDlPerU = value.takeIf { valid },
            medianMgDlPerU = value.takeIf { valid && index >= 4 },
            bolusUnits = 25.0,
            basalUnits = 18.0,
        )
    },
)

internal class FakeDailyBalancePort : DailyBalancePort {
    var model: DailyBalanceModel = series()
    var failure: Throwable? = null
    var hang = false
    var loads = 0

    override suspend fun load(): DailyBalanceModel {
        loads += 1
        if (hang) awaitCancellation()
        failure?.let { throw it }
        return model
    }
}
