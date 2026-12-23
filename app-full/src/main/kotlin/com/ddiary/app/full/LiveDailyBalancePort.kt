package com.ddiary.app.full

import com.ddiary.common.Clock
import com.ddiary.model.BalanceDay
import com.ddiary.model.DailyBalanceIsfService
import com.ddiary.ui.full.analytics.DailyBalanceModel
import com.ddiary.ui.full.analytics.DailyBalancePoint
import com.ddiary.ui.full.analytics.DailyBalancePort
import java.time.LocalDate
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.withContext

/** The Analytics card over [DailyBalanceIsfService], computed on [context] (UI spec 0008). */
internal class LiveDailyBalancePort(
    private val service: DailyBalanceIsfService,
    private val clock: Clock,
    private val context: CoroutineContext,
) : DailyBalancePort {
    override suspend fun load(): DailyBalanceModel = withContext(context) {
        service.seriesAt(clock.nowUtcEpochMs())
            ?.let { days -> DailyBalanceModel.Series(days.map { it.point() }) }
            ?: DailyBalanceModel.NoCarbFactor
    }

    private fun BalanceDay.point() = DailyBalancePoint(
        date = LocalDate.ofEpochDay(epochDay),
        isfMgDlPerU = isfMgDlPerU,
        medianMgDlPerU = medianMgDlPerU,
        bolusUnits = bolusUnits,
        basalUnits = basalUnits,
    )
}
