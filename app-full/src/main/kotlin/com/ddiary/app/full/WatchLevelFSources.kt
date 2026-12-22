package com.ddiary.app.full

import com.ddiary.domain.glucose.DisplayUnit
import com.ddiary.forecast.ForecastHealth
import com.ddiary.model.ModelSnapshot
import com.ddiary.ui.full.home.WatchForecast
import com.ddiary.ui.full.home.WatchForecastHint
import com.ddiary.ui.full.home.WatchForecastPoint
import com.ddiary.ui.full.home.watchForecast
import com.ddiary.ui.full.home.watchIob
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.flow.StateFlow

/** The Level B alert flag and the Level F values of one feed request, ready to serve (spec 8.2, D251). */
internal data class WatchLevelFValues(
    val hypoAlert: Boolean = false,
    val predictIob: String? = null,
    val forecast: WatchForecast = WatchForecast.NONE,
    val hint: String? = null,
)

/** Where the `full` feed reads its live state; the mapping itself lives in `:ui-full`. */
internal class WatchLevelFSources(
    private val forecast: StateFlow<ForecastState>,
    private val snapshotAt: suspend (timeMs: Long, utcOffsetSeconds: Int) -> ModelSnapshot,
    private val hypoAlert: HypoAlertState,
    private val hintText: (WatchForecastHint) -> String,
) {
    suspend fun values(
        nowMs: Long,
        utcOffsetSeconds: Int,
        latestReadingMs: Long?,
        unit: DisplayUnit,
    ): WatchLevelFValues {
        val points = (forecast.value as? ForecastState.Ready)?.result
            ?.takeIf { it.health == ForecastHealth.OK }
            ?.points?.map { WatchForecastPoint(it.timeMs, it.mgDl, it.lowMgDl, it.highMgDl) }
        val mapped = watchForecast(points, latestReadingMs, nowMs, unit)
        return WatchLevelFValues(
            hypoAlert = hypoAlert.isActive,
            predictIob = iob(nowMs, utcOffsetSeconds),
            forecast = mapped,
            hint = mapped.hint?.let(hintText),
        )
    }

    // The snapshot service logs its own failure, so the field is simply omitted here.
    private suspend fun iob(nowMs: Long, utcOffsetSeconds: Int): String? {
        val snapshot = runCatching { snapshotAt(nowMs, utcOffsetSeconds) }
        val failure = snapshot.exceptionOrNull()
        if (failure is CancellationException || failure is Error) throw failure
        return snapshot.getOrNull()?.let { watchIob(it.iobUnits) }
    }
}
