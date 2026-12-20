package com.ddiary.ui.full.analytics

import com.ddiary.insights.AgpBin
import com.ddiary.insights.AmbulatoryGlucoseProfile
import com.ddiary.insights.AnalyticsPeriod
import com.ddiary.insights.AnalyticsPeriod.DAYS_14
import com.ddiary.insights.PeriodMetrics
import com.ddiary.insights.Sufficiency
import com.ddiary.insights.TargetRange
import com.ddiary.domain.glucose.GlucoseValue
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.emitAll

internal const val DAY_MS = 86_400_000L
internal const val NOW_MS = 1_800_000_000_000L

internal fun bin(median: Double) =
    AgpBin(median - 60.0, median - 25.0, median, median + 30.0, median + 70.0)

/** 96 bins with the given indices filled; the median follows the index so extremes are known. */
internal fun profile(filled: IntRange? = 0..95): AmbulatoryGlucoseProfile = AmbulatoryGlucoseProfile(
    List(96) { index -> if (filled != null && index in filled) bin(100.0 + index) else null },
)

/** An ENOUGH-style result; tests vary the bands, means and profile through `copy`. */
internal fun metrics(
    sufficiency: Sufficiency = Sufficiency.ENOUGH,
    period: AnalyticsPeriod = DAYS_14,
    coverage: Double = 0.84,
    targetRange: TargetRange = TargetRange.DEFAULT,
): PeriodMetrics = PeriodMetrics(
    period = period,
    targetRange = targetRange,
    windowStartUtcMs = NOW_MS - period.days * DAY_MS,
    windowEndUtcMs = NOW_MS,
    sufficiency = sufficiency,
    coverage = coverage,
    daysWithData = 13,
    filledSlots = 1000,
    inRange = 0.69,
    below = 0.05,
    veryLow = 0.004,
    above = 0.26,
    veryHigh = 0.06,
    meanMgDl = 154.0,
    cvPercent = 29.4,
    gmiPercent = 7.1,
    gmiMmolPerMol = 54.2,
    agp = profile(),
)

internal fun noData(period: AnalyticsPeriod = DAYS_14): PeriodMetrics = metrics(Sufficiency.NO_DATA, period, 0.0).copy(
    inRange = 0.0,
    below = 0.0,
    veryLow = 0.0,
    above = 0.0,
    veryHigh = 0.0,
    meanMgDl = null,
    cvPercent = null,
    gmiPercent = null,
    gmiMmolPerMol = null,
    agp = profile(null),
)

internal fun range(lowMgDl: Double, highMgDl: Double): TargetRange =
    TargetRange(GlucoseValue.fromMgDl(lowMgDl), GlucoseValue.fromMgDl(highMgDl))

internal class FakeAnalyticsSource : AnalyticsSource {
    val metricsFlow = MutableSharedFlow<PeriodMetrics>(replay = 1)
    var metricsFailure: Throwable? = null
    var failureAfterResult: Throwable? = null
    var selectFailure: Throwable? = null
    var metricsCollections = 0
    var refreshes = 0
    val selected = mutableListOf<AnalyticsPeriod>()

    override fun metrics(): Flow<PeriodMetrics> = flow {
        metricsCollections += 1
        metricsFailure?.let { throw it }
        failureAfterResult?.let {
            emit(metricsFlow.first())
            throw it
        }
        emitAll(metricsFlow)
    }

    override fun refresh() {
        refreshes += 1
    }

    override suspend fun selectPeriod(period: AnalyticsPeriod) {
        selected += period
        selectFailure?.let { throw it }
    }
}
