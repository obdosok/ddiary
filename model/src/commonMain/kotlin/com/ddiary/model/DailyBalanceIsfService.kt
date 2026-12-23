package com.ddiary.model

import com.ddiary.common.IdGenerator
import com.ddiary.common.LocalOffsetResolver
import com.ddiary.common.Logger
import com.ddiary.common.TraceId
import kotlinx.coroutines.flow.first

/** Reads the windows of the daily-balance ISF and computes the series (spec 0011 Behavior 15). */
class DailyBalanceIsfService(
    private val sources: DailyBalanceSources,
    private val offsets: LocalOffsetResolver,
    logger: Logger,
    private val idGenerator: IdGenerator,
) {
    private val reads = GuardedReads(logger)

    /** The series of the windows ended at [timeMs]; null without a carb factor. */
    suspend fun seriesAt(timeMs: Long): List<BalanceDay>? {
        val traceId = TraceId(idGenerator.nextId())
        val carbFactor = reads.profile(traceId, timeMs) {
            resolveProfileParameters(sources.profile.observe().first(), isfDefault = null).first.carbFactor?.value
        } ?: return null
        val count = DailyBalanceIsf.SERIES_DAYS + DailyBalanceIsf.MEDIAN_DAYS - 1
        val windows = DailyBalanceIsf.windows(timeMs, offsets, count)
        val from = windows.first().startMs
        val to = windows.last().endMs
        val doses = reads.diary(traceId, timeMs) { sources.insulin.observeDosesBetween(from, to).first() }
        val eaten = reads.diary(traceId, timeMs) {
            sources.meals.observeMealsBetween(from, to).first().map { TimedMeal(it.eventTime.utcEpochMs, it.meal) }
        }
        val days = windows.map { window ->
            // One window at a time, so the memory held for glucose does not grow with the period.
            val glucose = reads.diary(traceId, timeMs) {
                sources.samples.readAutomaticSamplesBetween(
                    window.startMs - DailyBalanceIsf.ANCHOR_REACH_MS,
                    window.endMs + DailyBalanceIsf.ANCHOR_REACH_MS + 1,
                ).map { GlucosePoint(it.utcEpochMs, it.value.mgDl) }
            }
            DailyBalanceIsf.day(window, eaten, doses, glucose, carbFactor)
        }
        return DailyBalanceIsf.series(days)
    }
}
